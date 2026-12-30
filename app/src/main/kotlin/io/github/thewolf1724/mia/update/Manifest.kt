package io.github.thewolf1724.mia.update

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.KeyFactory
import java.security.Signature
import java.security.spec.X509EncodedKeySpec
import java.util.Base64

/*
 * Lado sin Android del actualizador. Es el ÚNICO código de MIA con acceso a la red: solo hace GET anónimos a
 * las releases del repositorio público; no envía datos, cookies ni identificadores.
 */

private const val RELEASES = "https://github.com/TheWolf1724/Mia/releases"

/** Clave pública con la que se firman los manifiestos; la privada no está en el repositorio. */
internal const val UPDATE_KEY = "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAEHdA106zGO76v4AaOPGf57WgojHhf4/DqzNcwmqbms6X0x7wwkgRsTraakJft7KHBzg1U31hinvzK8SG/bDiUHQ=="

private val HOSTS = setOf("github.com", "objects.githubusercontent.com", "release-assets.githubusercontent.com")
private const val MAX_APK = 100L * 1024 * 1024
private val VERSION = Regex("""\d{1,3}\.\d{1,2}\.\d{1,2}""")

data class UpdateInfo(val versionName: String, val versionCode: Int, val sha256: String, val size: Long, val notes: String) {
    val apkUrl get() = "$RELEASES/download/v$versionName/MIA-$versionName.apk"
}

/** Comprueba la firma ECDSA P-256 del manifiesto y lo interpreta. null si algo no cuadra. */
internal fun readManifest(data: ByteArray, signature: ByteArray, publicKey: String = UPDATE_KEY): UpdateInfo? = runCatching {
    val key = KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(Base64.getDecoder().decode(publicKey)))
    val verifier = Signature.getInstance("SHA256withECDSA").apply { initVerify(key); update(data) }
    if (!verifier.verify(signature)) return null
    val fields = data.decodeToString().lines().filter { '=' in it }.associate { it.substringBefore('=') to it.substringAfter('=') }
    val name = fields.getValue("versionName")
    val code = fields.getValue("versionCode").toInt()
    val sha = fields.getValue("sha256")
    val size = fields.getValue("size").toLong()
    if (!VERSION.matches(name) || code <= 0 || !Regex("[0-9a-f]{64}").matches(sha) || size !in 1..MAX_APK) return null
    UpdateInfo(name, code, sha, size, fields["notes"].orEmpty().take(600))
}.getOrNull()

internal fun allowed(url: URL) = url.protocol == "https" && url.host in HOSTS

/** GET siguiendo a mano las redirecciones, todas ellas dentro de la lista de servidores de GitHub. */
internal fun <T> get(address: String, readTimeoutMs: Int = 8_000, read: (InputStream) -> T): T {
    var url = URL(address)
    repeat(5) {
        if (!allowed(url)) throw IOException("Servidor no permitido")
        val connection = url.openConnection() as HttpURLConnection
        try {
            connection.instanceFollowRedirects = false
            connection.connectTimeout = if (readTimeoutMs > 8_000) 15_000 else 4_000
            connection.readTimeout = readTimeoutMs
            connection.useCaches = false
            connection.setRequestProperty("User-Agent", "MIA")
            when (val status = connection.responseCode) {
                200 -> return connection.inputStream.use(read)
                301, 302, 303, 307, 308 -> url = URL(url, connection.getHeaderField("Location") ?: throw IOException("Sin destino"))
                else -> throw IOException("HTTP $status")
            }
        } finally {
            connection.disconnect()
        }
    }
    throw IOException("Demasiadas redirecciones")
}

private fun InputStream.readSmall(): ByteArray {
    val out = ByteArrayOutputStream()
    val buffer = ByteArray(4096)
    while (true) {
        val n = read(buffer)
        if (n < 0) return out.toByteArray()
        out.write(buffer, 0, n)
        if (out.size() > 16 * 1024) throw IOException("Manifiesto demasiado grande")
    }
}

/** Manifiesto de la última release; lanza IOException si no hay red o no es de fiar. */
internal fun latestRelease(): UpdateInfo {
    val data = get("$RELEASES/latest/download/update.txt") { it.readSmall() }
    val signature = get("$RELEASES/latest/download/update.sig") { it.readSmall() }
    return readManifest(data, signature) ?: throw IOException("Firma no válida")
}
