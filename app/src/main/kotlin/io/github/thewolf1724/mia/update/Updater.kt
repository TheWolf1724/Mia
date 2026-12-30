package io.github.thewolf1724.mia.update

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.thewolf1724.mia.BuildConfig
import io.github.thewolf1724.mia.MiaApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.time.LocalDateTime
import java.time.ZoneId

/** Estado del actualizador; vive en el proceso y lo observan Hoy y Ajustes. */
object Updater {
    var available by mutableStateOf<UpdateInfo?>(null)
        private set
    var busy by mutableStateOf(false)
        private set
    var message by mutableStateOf<String?>(null)
        internal set

    private val scope = MainScope()
    /** Al abrir MIA: si no se ha buscado desde las 15:00 más recientes (p. ej. móvil apagado a esa hora). */
    fun checkIfDue(context: Context) {
        val prefs = context.getSharedPreferences("update", Context.MODE_PRIVATE)
        val slot = lastUpdateSlot(LocalDateTime.now()).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val done = prefs.getLong("checked", 0) >= slot
        if (done && (available != null || prefs.getBoolean("current", false))) return
        check(context, manual = false)
    }

    fun check(context: Context, manual: Boolean) {
        if (busy) return
        val prefs = context.applicationContext.getSharedPreferences("update", Context.MODE_PRIVATE)
        busy = true
        if (manual) message = "Buscando…"
        scope.launch {
            val found = runCatching { withContext(Dispatchers.IO) { latestRelease() } }.getOrNull()
            busy = false
            if (found == null) {
                if (manual) message = "No se ha podido comprobar. Revisa la conexión e inténtalo de nuevo."
                return@launch
            }
            available = found.takeIf { it.versionCode > BuildConfig.VERSION_CODE }
            prefs.edit().putLong("checked", System.currentTimeMillis()).putBoolean("current", available == null).apply()
            message = if (manual && available == null) "Ya tienes la última versión." else null
        }
    }

    /** Descarga, verifica y entrega el APK a Android, que siempre pide confirmación. */
    fun install(context: Context) {
        val info = available ?: return
        if (busy) return
        val app = context.applicationContext
        if (!app.packageManager.canRequestPackageInstalls()) {
            message = "Permite que MIA instale actualizaciones y vuelve a pulsar Actualizar."
            runCatching {
                context.startActivity(
                    Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${app.packageName}"))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }
            return
        }
        busy = true
        message = "Descargando…"
        scope.launch {
            val error = withContext<String?>(Dispatchers.IO) {
                val apk = File(app.cacheDir, "update.apk")
                try {
                    download(info, apk)
                    if (!sameApp(app, apk)) "El archivo descargado no es una versión legítima de MIA. No se ha instalado."
                    else {
                        val saved = runCatching { (app as MiaApp).repository.saveSnapshot() }.getOrDefault(false)
                        if (!saved && isBigUpdate(BuildConfig.VERSION_NAME, info.versionName))
                            "No se ha podido asegurar una copia de tus datos, así que no se ha actualizado."
                        else {
                            commit(app, apk)
                            null
                        }
                    }
                } catch (e: Exception) {
                    "No se ha podido descargar la actualización."
                } finally {
                    apk.delete()
                }
            }
            busy = false
            message = error
        }
    }

    private fun download(info: UpdateInfo, target: File) {
        val digest = MessageDigest.getInstance("SHA-256")
        var total = 0L
        get(info.apkUrl, readTimeoutMs = 60_000) { input ->
            target.outputStream().use { out ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    total += n
                    if (total > info.size) throw IOException("Tamaño inesperado")
                    digest.update(buffer, 0, n)
                    out.write(buffer, 0, n)
                }
            }
        }
        val sha = digest.digest().joinToString("") { "%02x".format(it) }
        if (total != info.size || sha != info.sha256) throw IOException("El archivo no coincide")
    }

    /** Mismo paquete, versión posterior y firmado con el mismo certificado que la app instalada. */
    @Suppress("DEPRECATION")
    private fun sameApp(context: Context, apk: File): Boolean {
        val pm = context.packageManager
        val flags = if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES or PackageManager.GET_SIGNATURES
        else PackageManager.GET_SIGNATURES
        fun certificates(p: PackageInfo): Set<Signature> {
            val modern = if (Build.VERSION.SDK_INT >= 28) p.signingInfo?.apkContentsSigners else null
            return (modern ?: p.signatures).orEmpty().toSet()
        }
        val new = pm.getPackageArchiveInfo(apk.path, flags) ?: return false
        val old = pm.getPackageInfo(context.packageName, flags)
        val newCode = if (Build.VERSION.SDK_INT >= 28) new.longVersionCode else new.versionCode.toLong()
        val mine = certificates(old)
        return new.packageName == context.packageName && newCode > BuildConfig.VERSION_CODE &&
            mine.isNotEmpty() && certificates(new) == mine
    }

    private fun commit(context: Context, apk: File) {
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
        params.setAppPackageName(context.packageName)
        val id = installer.createSession(params)
        installer.openSession(id).use { session ->
            session.openWrite("mia.apk", 0, apk.length()).use { out ->
                apk.inputStream().use { it.copyTo(out) }
                session.fsync(out)
            }
            // El sistema añade el resultado al Intent: tiene que ser mutable (y explícito, a nuestro receptor).
            val mutable = if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0
            val result = PendingIntent.getBroadcast(
                context, id, Intent(context, InstallReceiver::class.java), PendingIntent.FLAG_UPDATE_CURRENT or mutable,
            )
            session.commit(result.intentSender)
        }
    }
}

class InstallReceiver : BroadcastReceiver() {
    @Suppress("DEPRECATION")
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION ->
                intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)?.let {
                    // Android no deja abrir la confirmación si MIA ya no está a la vista.
                    Updater.message = "Si no aparece la confirmación, vuelve a pulsar Actualizar sin salir de MIA."
                    runCatching { context.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                }
            PackageInstaller.STATUS_SUCCESS -> Unit
            else -> Updater.message = "No se ha instalado la actualización."
        }
    }
}
