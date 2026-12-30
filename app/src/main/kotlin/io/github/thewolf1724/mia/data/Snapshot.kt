package io.github.thewolf1724.mia.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import io.github.thewolf1724.mia.core.Settings
import io.github.thewolf1724.mia.update.isBigUpdate
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileOutputStream
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/*
 * Copia automática que protege de una actualización que pierda o altere datos.
 *
 * Seguridad: vive en el almacenamiento privado de la app (fuera de las copias del sistema), cifrada y autenticada
 * con AES-256-GCM y una clave del Keystore que no se puede extraer. Nunca se lee de ningún otro sitio. Un archivo
 * cambiado, truncado o ajeno no supera la autenticación y se ignora sin interpretar su contenido.
 */

internal data class Snapshot(val version: String, val data: BackupData)

private val HEADER = byteArrayOf('M'.code.toByte(), 'I'.code.toByte(), 'A'.code.toByte(), 'S'.code.toByte(), 1)
private const val TAG_BITS = 128
private const val MAX_BYTES = 50L * 1024 * 1024

internal fun sealSnapshot(version: String, data: BackupData, key: SecretKey): ByteArray {
    val plain = ByteArrayOutputStream().also { out ->
        DataOutputStream(out).apply { writeUTF(version); write(BackupCodec.encode(data)); flush() }
    }.toByteArray()
    try {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key); updateAAD(HEADER) }
        val body = cipher.doFinal(plain)
        return HEADER + byteArrayOf(cipher.iv.size.toByte()) + cipher.iv + body
    } finally {
        plain.fill(0)
    }
}

/** null si el archivo no es exactamente uno escrito con esta clave. */
internal fun openSnapshot(file: ByteArray, key: SecretKey): Snapshot? = runCatching {
    require(file.size > HEADER.size + 1 && file.copyOfRange(0, HEADER.size).contentEquals(HEADER))
    val ivSize = file[HEADER.size].toInt()
    val start = HEADER.size + 1 + ivSize
    require(ivSize in 12..16 && file.size > start)
    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
    cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, file, HEADER.size + 1, ivSize))
    cipher.updateAAD(HEADER)
    val plain = cipher.doFinal(file, start, file.size - start)
    try {
        val input = DataInputStream(ByteArrayInputStream(plain))
        val version = input.readUTF()
        Snapshot(version, BackupCodec.decode(input.readBytes()))
    } finally {
        plain.fill(0)
    }
}.getOrNull()

/** Base recién creada y vacía: ni bienvenida hecha ni nada apuntado. */
internal fun BackupData.isBlank() = entries.isEmpty() && periodDays.isEmpty() && reminders.isEmpty() &&
    !SettingsCodec.decode(settings).onboardingDone

/** Ajustes sin lo que cambia solo con el uso diario. */
private fun Settings.essential() = copy(
    periodSnoozedUntil = null, periodEndedOn = null, periodFromFlow = emptySet(), confirmedLong = emptySet(),
    pregnancyAsked = null, lastBackup = null, forgottenAdded = 0, pausedSince = null, pauses = emptyList(),
)

/** ¿Falta o ha cambiado algo de lo que había? Lo añadido después no cuenta. */
internal fun lostSomething(before: BackupData, now: BackupData): Boolean {
    val entries = now.entries.toHashSet()
    val categories = now.categories.associateBy { it.id }
    val options = now.options.associateBy { it.id }
    val reminders = now.reminders.toHashSet()
    return !now.periodDays.containsAll(before.periodDays) ||
        before.entries.any { it !in entries } ||
        before.reminders.any { it !in reminders } ||
        before.categories.any { old ->
            categories[old.id].let { new ->
                if (old.builtin) new == null || new.name != old.name || new.hidden != old.hidden || new.key != old.key else new != old
            }
        } ||
        before.options.any { old ->
            options[old.id].let { new ->
                if (old.builtin) new == null || new.name != old.name || new.hidden != old.hidden || new.categoryId != old.categoryId
                else new != old
            }
        } ||
        !SettingsCodec.decode(now.settings).confirmedLong.containsAll(SettingsCodec.decode(before.settings).confirmedLong) ||
        SettingsCodec.decode(before.settings).essential() != SettingsCodec.decode(now.settings).essential()
}

/**
 * Se restaura si la base ha aparecido vacía, o si tras una actualización grande falta algo.
 * [checked] es la última versión ya comprobada (para no repetirlo) y [stale] avisa de que hubo cambios
 * que no llegaron a la copia: entonces lo que «falta» puede haberse borrado a propósito.
 */
internal fun needsRestore(snapshot: Snapshot, now: BackupData, version: String, checked: String?, stale: Boolean): Boolean =
    !snapshot.data.isBlank() &&
        (now.isBlank() || (!stale && isBigUpdate(checked ?: snapshot.version, version) && lostSomething(snapshot.data, now)))

/**
 * Si una versión transforma datos a propósito (renombrar una opción, cambiar unidades...), debe hacer aquí lo
 * mismo con la copia antigua antes de compararla; si no, se interpretaría como una pérdida y se desharía.
 */
internal fun upgradeSnapshot(snapshot: Snapshot): Snapshot = snapshot

/** Lo de la copia manda; se conserva además lo que se haya añadido después. */
internal fun mergeSnapshot(before: BackupData, now: BackupData): BackupData {
    if (now.isBlank()) return before
    val categoryIds = before.categories.map { it.id }.toSet()
    val categoryKeys = before.categories.map { it.key }.filter { it.isNotEmpty() }.toSet()
    val categories = before.categories + now.categories.filter { it.id !in categoryIds && it.key !in categoryKeys }
    val known = categories.map { it.id }.toSet()
    val optionIds = before.options.map { it.id }.toSet()
    val options = before.options + now.options.filter { it.id !in optionIds && it.categoryId in known }
    val knownOptions = options.map { it.id }.toSet()
    val used = before.entries.map { Triple(it.date, it.categoryId, it.optionId) }.toSet()
    val entries = before.entries + now.entries.filter {
        Triple(it.date, it.categoryId, it.optionId) !in used && it.categoryId in known &&
            (it.optionId == null || it.optionId in knownOptions)
    }
    val reminderIds = before.reminders.map { it.id }.toSet()
    val current = SettingsCodec.decode(now.settings)
    val old = SettingsCodec.decode(now.settings + before.settings)
    val settings = keepPrivacy(current, old).copy(pin = current.pin ?: old.pin)
    val merged = BackupData(
        SettingsCodec.encode(settings), categories, options, entries, before.periodDays + now.periodDays,
        before.reminders + now.reminders.filter { it.id !in reminderIds },
    )
    return if (runCatching { BackupCodec.validate(merged) }.isSuccess) merged else before
}

internal sealed interface Stored {
    data object Absent : Stored
    data object Unreadable : Stored
    data class Valid(val snapshot: Snapshot) : Stored
}

/** El archivo, su clave y el estado de la última comprobación. */
internal object SnapshotStore {
    private const val FILE = "auto.snapshot"
    const val UNDO = "preimport.snapshot"
    private const val UNDO_DAYS = 30L
    private const val ALIAS = "mia_snapshot_v1"
    private const val KEYSTORE = "AndroidKeyStore"

    private fun file(context: Context, name: String = FILE) = File(context.noBackupFilesDir, name)

    fun canUndo(context: Context): Boolean {
        val file = file(context, UNDO)
        if (file.isFile && System.currentTimeMillis() - file.lastModified() > UNDO_DAYS * 86_400_000) file.delete()
        return file.isFile
    }

    fun rememberImport(context: Context, data: BackupData) =
        prefs(context).edit().putInt("imported", BackupCodec.encode(data).hashCode()).apply()

    /** ¿Siguen los datos tal como los dejó la última importación? */
    fun isLastImport(context: Context, data: BackupData) =
        prefs(context).getInt("imported", 0) == BackupCodec.encode(data).hashCode()

    fun discardUndo(context: Context) { file(context, UNDO).delete() }
    private fun prefs(context: Context) = context.getSharedPreferences("snapshot", Context.MODE_PRIVATE)

    private fun existingKey(): SecretKey? =
        KeyStore.getInstance(KEYSTORE).apply { load(null) }.getKey(ALIAS, null) as? SecretKey

    private fun newKey(): SecretKey = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE).apply {
        init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
    }.generateKey()

    fun read(context: Context, name: String = FILE): Stored {
        val file = file(context, name)
        if (!file.exists()) return Stored.Absent
        val snapshot = runCatching {
            require(file.length() <= MAX_BYTES)
            openSnapshot(file.readBytes(), requireNotNull(existingKey()))
        }.getOrNull()
        return if (snapshot == null) Stored.Unreadable else Stored.Valid(snapshot)
    }

    fun exists(context: Context) = file(context).isFile

    /** Conserva una copia que no se puede leer en vez de escribir encima. */
    fun setAside(context: Context) {
        val file = file(context)
        check(file.renameTo(File(file.parentFile, "$FILE.bad"))) { "No se pudo apartar la copia" }
    }

    /** Sustitución atómica: un corte a medias deja la copia anterior. */
    fun write(context: Context, version: String, data: BackupData, name: String = FILE) {
        val target = file(context, name)
        val tmp = File(target.parentFile, "$name.tmp")
        FileOutputStream(tmp).use { it.write(sealSnapshot(version, data, existingKey() ?: newKey())); it.fd.sync() }
        if (!tmp.renameTo(target)) {
            tmp.delete()
            error("No se pudo guardar la copia")
        }
        if (name == FILE) prefs(context).edit().putBoolean("stale", false).commit()
    }

    fun checkedVersion(context: Context): String? = prefs(context).getString("checked", null)
    fun setChecked(context: Context, version: String) { prefs(context).edit().putString("checked", version).commit() }
    fun isStale(context: Context) = prefs(context).getBoolean("stale", false)
    fun markStale(context: Context) { if (!isStale(context)) prefs(context).edit().putBoolean("stale", true).commit() }

    fun delete(context: Context) {
        listOf(FILE, "$FILE.tmp", "$FILE.bad", UNDO, "$UNDO.tmp").forEach { File(context.noBackupFilesDir, it).delete() }
        prefs(context).edit().clear().commit()
        runCatching { KeyStore.getInstance(KEYSTORE).apply { load(null) }.deleteEntry(ALIAS) }
    }
}
