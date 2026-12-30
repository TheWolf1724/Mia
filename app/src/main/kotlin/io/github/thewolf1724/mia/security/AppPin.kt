package io.github.thewolf1724.mia.security

import android.content.Context
import android.os.SystemClock
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * PIN propio de MIA, para que conocer el PIN del móvil no baste. Solo se guarda su derivación (PBKDF2 con sal),
 * dentro de la base cifrada. No hay forma de recuperarlo: esa es la protección.
 */
object AppPin {
    const val MIN_DIGITS = 6
    private const val ITERATIONS = 310_000

    fun create(pin: CharArray): String {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        return "${salt.hex()}:${derive(pin, salt).hex()}"
    }

    fun matches(pin: CharArray, stored: String): Boolean = runCatching {
        val (salt, hash) = stored.split(":").map { it.unhex() }
        MessageDigest.isEqual(derive(pin, salt), hash)
    }.getOrDefault(false)

    /** Espera tras [fails] intentos fallidos: cinco libres y luego 30 s, doblando hasta una hora. */
    fun delaySeconds(fails: Int): Int = if (fails < 5) 0 else (30L shl minOf(fails - 5, 10)).coerceAtMost(3600).toInt()

    private fun prefs(context: Context) = context.getSharedPreferences("pin", Context.MODE_PRIVATE)

    fun waitSeconds(context: Context): Int {
        val p = prefs(context)
        val delay = delaySeconds(p.getInt("fails", 0))
        val since = p.getLong("at", 0)
        val now = SystemClock.elapsedRealtime()
        if (now < since) p.edit().putLong("at", now).commit() // reinicio: la espera empieza de nuevo
        return (delay - (now - minOf(since, now)) / 1000).toInt().coerceAtLeast(0)
    }

    fun failed(context: Context) {
        val p = prefs(context)
        p.edit().putInt("fails", p.getInt("fails", 0) + 1).putLong("at", SystemClock.elapsedRealtime()).commit()
    }

    fun succeeded(context: Context) { prefs(context).edit().clear().commit() }

    private fun derive(pin: CharArray, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(pin, salt, ITERATIONS, 256)
        return try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    private fun ByteArray.hex() = joinToString("") { "%02x".format(it) }
    private fun String.unhex() = chunked(2).map { it.toInt(16).toByte() }.toByteArray()
}
