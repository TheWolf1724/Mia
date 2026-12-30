package io.github.thewolf1724.mia.security

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.CharBuffer
import java.security.GeneralSecurityException
import java.security.SecureRandom
import java.text.Normalizer
import java.util.zip.DataFormatException
import java.util.zip.Deflater
import java.util.zip.Inflater
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Cifrado de copias exportables (SEC-BAK-02..04). Independiente del Keystore: se puede restaurar en otro móvil.
 *
 * Formato v1 (cabecera de 40 bytes, autenticada entera como AAD de AES-GCM):
 *   0..5   "MIABAK"
 *   6      versión de formato (1)
 *   7      KDF (1 = PBKDF2-HMAC-SHA256)
 *   8..11  iteraciones (int big-endian)
 *   12..27 sal aleatoria (16 bytes)
 *   28..39 nonce aleatorio (12 bytes)
 *   40..   AES-256-GCM(deflate(contenido)) con etiqueta de 128 bits
 *
 * Nota: la normativa prefiere Argon2id, pero no está en la plataforma Android y no añadimos dependencias nativas;
 * PBKDF2-HMAC-SHA256 con 600 000 iteraciones (recomendación OWASP) es la alternativa estándar. El byte de KDF
 * permite introducir Argon2id en una versión futura sin romper las copias antiguas.
 */
object BackupCrypto {
    private val MAGIC = "MIABAK".toByteArray(Charsets.US_ASCII)
    const val FORMAT_VERSION: Byte = 1
    const val KDF_PBKDF2_SHA256: Byte = 1
    const val HEADER_SIZE = 40
    const val DEFAULT_ITERATIONS = 600_000
    const val MIN_ITERATIONS = 100_000
    const val MAX_ITERATIONS = 10_000_000
    const val MAX_FILE_SIZE = 64 * 1024 * 1024
    const val MAX_PLAIN_SIZE = 32 * 1024 * 1024
    const val MIN_PASSPHRASE_CHARS = 12
    const val MIN_PASSPHRASE_WORDS = 5
    private const val SALT = 16
    private const val NONCE = 12
    private const val TAG_BITS = 128

    private val random = SecureRandom()

    /** SEC-BAK-05: al menos 12 caracteres o 5 palabras. */
    fun isAcceptablePassphrase(p: CharArray): Boolean {
        val trimmed = String(p).trim()
        val words = trimmed.split(Regex("\\s+")).count { it.isNotEmpty() }
        val varied = trimmed.lowercase().toSet().size >= 6 // fuera «aaaaaaaaaaaa» o «121212121212»
        val onlyDigits = trimmed.all { it.isDigit() } && trimmed.length < 16
        return varied && !onlyDigits && (trimmed.length >= MIN_PASSPHRASE_CHARS || words >= MIN_PASSPHRASE_WORDS)
    }

    fun encrypt(plain: ByteArray, passphrase: CharArray, iterations: Int = DEFAULT_ITERATIONS): ByteArray {
        require(iterations in MIN_ITERATIONS..MAX_ITERATIONS) { "Iteraciones fuera de rango" }
        require(plain.size <= MAX_PLAIN_SIZE) { "Copia demasiado grande" }
        val salt = ByteArray(SALT).also(random::nextBytes)
        val nonce = ByteArray(NONCE).also(random::nextBytes)
        val header = ByteBuffer.allocate(HEADER_SIZE).put(MAGIC).put(FORMAT_VERSION).put(KDF_PBKDF2_SHA256)
            .putInt(iterations).put(salt).put(nonce).array()
        val key = deriveKey(passphrase, salt, iterations)
        try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(TAG_BITS, nonce))
            cipher.updateAAD(header)
            val body = cipher.doFinal(deflate(plain))
            require(HEADER_SIZE + body.size <= MAX_FILE_SIZE) { "Copia demasiado grande" }
            return header + body
        } finally { key.fill(0) }
    }

    /** Lanza IllegalArgumentException si el archivo no es válido, se ha alterado o la frase no es la correcta. */
    fun decrypt(file: ByteArray, passphrase: CharArray): ByteArray {
        require(file.size in (HEADER_SIZE + TAG_BITS / 8)..MAX_FILE_SIZE) { "El archivo no es una copia de MIA válida" }
        val buf = ByteBuffer.wrap(file)
        val magic = ByteArray(MAGIC.size).also { buf.get(it) }
        require(magic.contentEquals(MAGIC)) { "El archivo no es una copia de MIA" }
        val version = buf.get()
        require(version == FORMAT_VERSION) { "Versión de copia no compatible ($version)" }
        require(buf.get() == KDF_PBKDF2_SHA256) { "Método de clave no compatible" }
        val iterations = buf.getInt()
        require(iterations in MIN_ITERATIONS..MAX_ITERATIONS) { "Parámetros de la copia fuera de rango" }
        val salt = ByteArray(SALT).also { buf.get(it) }
        val nonce = ByteArray(NONCE).also { buf.get(it) }
        val key = deriveKey(passphrase, salt, iterations)
        val compressed = try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(TAG_BITS, nonce))
            cipher.updateAAD(file, 0, HEADER_SIZE)
            cipher.doFinal(file, HEADER_SIZE, file.size - HEADER_SIZE)
        } catch (e: GeneralSecurityException) {
            throw IllegalArgumentException("Frase de paso incorrecta o copia dañada", e)
        } finally { key.fill(0) }
        return inflate(compressed)
    }

    private fun deriveKey(passphrase: CharArray, salt: ByteArray, iterations: Int): ByteArray {
        // NFC para que la misma frase escrita con teclados distintos dé la misma clave.
        val normalized = Normalizer.normalize(CharBuffer.wrap(passphrase), Normalizer.Form.NFC).toCharArray()
        val spec = PBEKeySpec(normalized, salt, iterations, 256)
        try {
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword(); normalized.fill('\u0000')
        }
    }

    private fun deflate(data: ByteArray): ByteArray {
        val d = Deflater(Deflater.BEST_COMPRESSION)
        try {
            d.setInput(data); d.finish()
            val out = ByteArrayOutputStream()
            val chunk = ByteArray(64 * 1024)
            while (!d.finished()) out.write(chunk, 0, d.deflate(chunk))
            return out.toByteArray()
        } finally { d.end() }
    }

    /** Con tope de tamaño para que un archivo manipulado no agote la memoria (bomba de descompresión). */
    private fun inflate(data: ByteArray): ByteArray {
        val inf = Inflater()
        try {
            inf.setInput(data)
            val out = ByteArrayOutputStream()
            val chunk = ByteArray(64 * 1024)
            while (!inf.finished()) {
                val n = inf.inflate(chunk)
                if (n == 0 && (inf.needsInput() || inf.needsDictionary())) throw IllegalArgumentException("Copia dañada")
                out.write(chunk, 0, n)
                require(out.size() <= MAX_PLAIN_SIZE) { "Copia demasiado grande" }
            }
            require(inf.remaining == 0) { "Copia dañada" }
            return out.toByteArray()
        } catch (e: DataFormatException) {
            throw IllegalArgumentException("Copia dañada", e)
        } finally { inf.end() }
    }
}
