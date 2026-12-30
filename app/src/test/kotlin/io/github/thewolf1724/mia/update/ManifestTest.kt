package io.github.thewolf1724.mia.update

import java.net.URL
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Manifiesto ficticio firmado con una clave de un solo uso (no la de publicación). */
class ManifestTest {
    private fun file(name: String) = javaClass.getResourceAsStream("/update/$name")!!.readBytes()
    private val data = file("update.txt")
    private val signature = file("update.sig")
    private val key = file("public.txt").decodeToString().trim()

    @Test fun validManifest() {
        val info = readManifest(data, signature, key)!!
        assertEquals("9.9.9", info.versionName)
        assertEquals(90909, info.versionCode)
        assertEquals("https://github.com/TheWolf1724/Mia/releases/download/v9.9.9/MIA-9.9.9.apk", info.apkUrl)
    }

    @Test fun tamperedOrForeignSignatureIsRejected() {
        assertNull(readManifest(data.decodeToString().replace("90909", "90910").toByteArray(), signature, key))
        assertNull(readManifest(data, signature)) // firmado con otra clave que la de la app
        assertNull(readManifest(data, ByteArray(70), key))
    }

    /** Recorre el camino real contra la release publicada; solo con la variable MIA_NET=1. */
    @Test fun publishedRelease() {
        if (System.getenv("MIA_NET") == null) return
        val info = latestRelease()
        val digest = java.security.MessageDigest.getInstance("SHA-256")
        val apk = get(info.apkUrl) { it.readBytes() }
        assertEquals(info.size, apk.size.toLong())
        assertEquals(info.sha256, digest.digest(apk).joinToString("") { "%02x".format(it) })
        println("Release ${info.versionName} verificada: ${info.size} bytes")
    }

    @Test fun onlyGitHubOverHttps() {
        assertTrue(allowed(URL("https://github.com/x")))
        assertFalse(allowed(URL("http://github.com/x")))
        assertFalse(allowed(URL("https://github.com.example.org/x")))
    }
}
