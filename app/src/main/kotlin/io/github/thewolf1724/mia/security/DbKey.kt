package io.github.thewolf1724.mia.security

import android.content.Context
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.security.keystore.StrongBoxUnavailableException
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Clave de la base de datos (SEC-STO-02/03/04/08).
 * - 256 bits aleatorios generados con SecureRandom en el primer arranque.
 * - Se guardan solo envueltos con una clave AES-256-GCM no exportable del Android Keystore (StrongBox si existe).
 * - El fichero envuelto va en noBackupFilesDir (además, las copias del sistema están desactivadas).
 * - Si la clave del Keystore se pierde o invalida, NO se borra nada: los ficheros ilegibles se apartan con
 *   el sufijo ".lost" y [KeyLoss] lo indica para que la UI ofrezca restaurar una copia.
 */
object DbKey {
    const val DB_NAME = "mia.db"
    private const val ALIAS = "mia_db_wrap_v1"
    private const val FILE = "mia_db.key"
    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val FILE_VERSION: Byte = 1

    private fun keyFile(c: Context) = File(c.noBackupFilesDir, FILE)

    /** Devuelve la clave en claro (solo en memoria). Crea una nueva si no existe ninguna. */
    @Synchronized
    fun obtain(context: Context): ByteArray {
        val file = keyFile(context)
        val db = context.getDatabasePath(DB_NAME)
        if (file.exists()) {
            try {
                return retrying { unwrap(file.readBytes()) }
            } catch (e: Exception) {
                // Solo los fallos permanentes apartan los datos; un error transitorio del Keystore se propaga.
                if (!isPermanentLoss(e)) throw e
                // Clave invalidada o perdida (restablecimiento, cambio de seguridad del móvil…): apartar, no borrar.
                KeyLoss.setAside(context, listOf(file) + dbFiles(context))
            }
        } else if (db.exists()) {
            // Base sin clave: es ilegible, pero no se borra en silencio.
            KeyLoss.setAside(context, dbFiles(context))
        }
        val raw = ByteArray(32).also { SecureRandom().nextBytes(it) }
        val tmp = File(file.parentFile, "$FILE.tmp")
        FileOutputStream(tmp).use { it.write(wrap(raw)); it.fd.sync() }
        if (!tmp.renameTo(file)) { tmp.delete(); throw IllegalStateException("No se pudo guardar la clave") }
        return raw
    }

    /** Algunos Keystore fallan de forma pasajera: se insiste antes de dar nada por perdido. */
    private fun <T> retrying(block: () -> T): T {
        repeat(2) {
            try { return block() } catch (e: Exception) { Thread.sleep(250) }
        }
        return block()
    }

    private fun isPermanentLoss(e: Exception): Boolean =
        e is android.security.keystore.KeyPermanentlyInvalidatedException || e is javax.crypto.AEADBadTagException ||
            e is java.security.UnrecoverableKeyException || e is KeyMissingException ||
            e is IllegalArgumentException || e is java.nio.BufferUnderflowException

    private class KeyMissingException : Exception()

    /** Clave en el formato "clave en bruto" de SQLCipher (x'…'), sin derivación PBKDF2 adicional. */
    fun sqlcipherPassphrase(raw: ByteArray): ByteArray {
        val hex = CharArray(64)
        val digits = "0123456789abcdef"
        raw.forEachIndexed { i, b -> hex[2 * i] = digits[(b.toInt() shr 4) and 0xF]; hex[2 * i + 1] = digits[b.toInt() and 0xF] }
        val out = ByteArray(67)
        out[0] = 'x'.code.toByte(); out[1] = '\''.code.toByte()
        for (i in 0 until 64) out[2 + i] = hex[i].code.toByte()
        out[66] = '\''.code.toByte()
        hex.fill('0')
        return out
    }

    /** Borrado criptográfico: elimina la entrada del Keystore y el fichero envuelto. */
    @Synchronized
    fun destroy(context: Context) {
        runCatching { KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }.deleteEntry(ALIAS) }
        keyFile(context).let { f ->
            if (f.exists()) { runCatching { f.writeBytes(ByteArray(f.length().toInt())) }; f.delete() }
        }
    }

    fun dbFiles(context: Context): List<File> {
        val db = context.getDatabasePath(DB_NAME)
        return listOf(db, File(db.path + "-wal"), File(db.path + "-shm"), File(db.path + "-journal"))
    }

    private fun wrappingKey(): SecretKey {
        val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        fun generate(strongBox: Boolean): SecretKey {
            val spec = KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .setRandomizedEncryptionRequired(true)
                .apply { if (strongBox && Build.VERSION.SDK_INT >= 28) setIsStrongBoxBacked(true) }
                .build()
            return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE).apply { init(spec) }.generateKey()
        }
        return if (Build.VERSION.SDK_INT >= 28) {
            try { generate(true) } catch (e: StrongBoxUnavailableException) { generate(false) }
        } else generate(false)
    }

    private fun wrap(raw: ByteArray): ByteArray {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, wrappingKey()) // IV aleatorio único generado por el Keystore
        val iv = cipher.iv
        val ct = cipher.doFinal(raw)
        return ByteBuffer.allocate(2 + iv.size + ct.size).put(FILE_VERSION).put(iv.size.toByte()).put(iv).put(ct).array()
    }

    private fun unwrap(data: ByteArray): ByteArray {
        val buf = ByteBuffer.wrap(data)
        require(buf.get() == FILE_VERSION)
        val iv = ByteArray(buf.get().toInt()).also { buf.get(it) }
        val ct = ByteArray(buf.remaining()).also { buf.get(it) }
        val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val key = ks.getKey(ALIAS, null) as? SecretKey ?: throw KeyMissingException()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
        return cipher.doFinal(ct).also { require(it.size == 32) }
    }
}

/** Aviso de pérdida de clave para la UI (SEC-STO-04): hay datos apartados que no se pueden leer. */
object KeyLoss {
    private const val SUFFIX = ".lost"

    fun happened(context: Context): Boolean =
        context.noBackupFilesDir.listFiles()?.any { it.name.endsWith(SUFFIX) } == true ||
            context.getDatabasePath(DbKey.DB_NAME).parentFile?.listFiles()?.any { it.name.endsWith(SUFFIX) } == true

    /** La persona usuaria acepta que esos datos ilegibles se eliminen. */
    fun dismiss(context: Context) {
        listOfNotNull(context.noBackupFilesDir, context.getDatabasePath(DbKey.DB_NAME).parentFile)
            .flatMap { it.listFiles()?.toList().orEmpty() }.filter { it.name.endsWith(SUFFIX) }.forEach { it.delete() }
    }

    internal fun setAside(context: Context, files: List<File>) {
        val stamp = System.currentTimeMillis()
        files.filter { it.exists() }.forEach { it.renameTo(File(it.parentFile, "${it.name}.$stamp$SUFFIX")) }
    }
}
