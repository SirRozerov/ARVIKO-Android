package arviko.app

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import arviko.datos.Actualizaciones
import arviko.datos.ApkPublicado
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.security.MessageDigest
import javax.net.ssl.HttpsURLConnection

/** Algo salió mal al actualizar; [mensaje] se muestra tal cual a la persona. */
class ErrorActualizacion(mensaje: String) : Exception(mensaje)

/**
 * «Actualizar ahora» (decisión del proyecto, 4 dic 2026): descarga el APK de la versión publicada en
 * GitHub y abre el instalador de Android. Nada se instala solo: Android siempre pide tocar «Instalar».
 *
 * Seguridad, antes de abrir el instalador:
 * 1. Solo se descarga de las versiones de este repositorio (ver [Actualizaciones.apkDe]).
 * 2. El archivo debe pesar lo anunciado y tener la huella SHA-256 publicada en la versión.
 * 3. Debe ser esta misma app, más nueva y firmada con la MISMA llave que la instalada
 *    (Android también rechaza una actualización con otra firma).
 * Sin datos del usuario: solo peticiones GET a GitHub. El APK se guarda en la caché privada de la app
 * y se borra al empezar otra descarga.
 */
object Actualizador {
    private const val CARPETA = "actualizacion"

    /** Vuelve a pedir la lista de versiones y busca el APK de [version] (null: no lo hay o falta su huella). */
    suspend fun apkDe(version: String): ApkPublicado? = withContext(Dispatchers.IO) {
        val (codigo, cuerpo) = pedirLanzamientos()
        if (codigo !in 200..299) throw ErrorActualizacion("No se pudo hablar con GitHub. Prueba más tarde.")
        Actualizaciones.apkDe(cuerpo, version)
    }

    /**
     * Descarga con reanudación: si se corta, sigue donde iba (hasta 4 intentos). [alProgreso] recibe
     * (bytes descargados, total). Devuelve el archivo ya comprobado (tamaño y SHA-256).
     */
    suspend fun descargar(c: Context, apk: ApkPublicado, alProgreso: (Long, Long) -> Unit): File = withContext(Dispatchers.IO) {
        val dir = File(c.cacheDir, CARPETA).apply { mkdirs() }
        val destino = File(dir, "arviko-${apk.sha256.take(16)}.apk")
        // Un solo APK a la vez: los de otras versiones se borran (son de la caché de la app).
        dir.listFiles()?.filter { it != destino }?.forEach { it.delete() }
        if (destino.length() > apk.bytes) destino.delete()
        var fallos = 0
        while (destino.length() < apk.bytes) {
            ensureActive()
            try {
                tramo(apk, destino, alProgreso)
            } catch (e: IOException) {
                if (++fallos >= 4) throw ErrorActualizacion("La descarga se cortó varias veces. Revisa la conexión y vuelve a probar: seguirá donde iba.")
                delay(2_000L * fallos)
            }
        }
        if (destino.length() != apk.bytes) { destino.delete(); throw ErrorActualizacion("El archivo descargado no tiene el tamaño esperado.") }
        if (sha256(destino) != apk.sha256.lowercase()) {
            destino.delete()
            throw ErrorActualizacion("El archivo descargado no coincide con la huella publicada. No se instala, por seguridad.")
        }
        destino
    }

    private suspend fun tramo(apk: ApkPublicado, destino: File, alProgreso: (Long, Long) -> Unit) {
        val ya = destino.length()
        val c = java.net.URL(apk.url).openConnection() as HttpsURLConnection
        c.connectTimeout = 15_000; c.readTimeout = 30_000
        c.useCaches = false
        c.instanceFollowRedirects = true
        c.setRequestProperty("User-Agent", "ARVIKO")
        if (ya > 0) c.setRequestProperty("Range", "bytes=$ya-")
        try {
            val codigo = c.responseCode
            val anadir = when (codigo) {
                206 -> true
                200 -> false   // El servidor no admite seguir: se empieza de nuevo.
                else -> throw IOException("HTTP $codigo")
            }
            // GitHub redirige a su almacén, siempre por HTTPS.
            if (c.url.protocol != "https") throw ErrorActualizacion("La descarga no es segura (sin HTTPS).")
            var hecho = if (anadir) ya else 0L
            c.inputStream.use { entrada ->
                FileOutputStream(destino, anadir).use { salida ->
                    val buf = ByteArray(64 * 1024)
                    var ultimo = 0L
                    while (true) {
                        kotlin.coroutines.coroutineContext.ensureActive()
                        val n = entrada.read(buf)
                        if (n < 0) break
                        hecho += n
                        if (hecho > apk.bytes) throw ErrorActualizacion("El archivo es más grande de lo anunciado. No se instala.")
                        salida.write(buf, 0, n)
                        if (hecho - ultimo >= 256 * 1024) { ultimo = hecho; alProgreso(hecho, apk.bytes) }
                    }
                }
            }
            alProgreso(hecho, apk.bytes)
        } finally { c.disconnect() }
    }

    private fun sha256(f: File): String {
        val d = MessageDigest.getInstance("SHA-256")
        f.inputStream().use { e -> val buf = ByteArray(64 * 1024); while (true) { val n = e.read(buf); if (n < 0) break; d.update(buf, 0, n) } }
        return d.digest().joinToString("") { "%02x".format(it) }
    }

    /** true si [apk] es esta misma app, más nueva y firmada con la misma llave que la instalada. */
    fun esActualizacionLegitima(c: Context, apk: File): Boolean = runCatching {
        val pm = c.packageManager
        @Suppress("DEPRECATION")
        val flags = if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES
        val nuevo = pm.getPackageArchiveInfo(apk.path, flags) ?: return false
        val instalada = pm.getPackageInfo(c.packageName, flags)
        if (nuevo.packageName != c.packageName) return false
        if (codigo(nuevo) <= codigo(instalada)) return false
        val a = huellas(nuevo); val b = huellas(instalada)
        a.isNotEmpty() && a == b
    }.getOrDefault(false)

    @Suppress("DEPRECATION")
    private fun codigo(p: PackageInfo): Long = if (Build.VERSION.SDK_INT >= 28) p.longVersionCode else p.versionCode.toLong()

    @Suppress("DEPRECATION")
    private fun huellas(p: PackageInfo): Set<String> {
        // La llave con la que está firmado el APK ahora (en los dos lados se mira lo mismo).
        val firmas = if (Build.VERSION.SDK_INT >= 28) p.signingInfo?.apkContentsSigners else p.signatures
        return firmas.orEmpty().map { s ->
            MessageDigest.getInstance("SHA-256").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }
        }.toSet()
    }

    /** Android 8+ pide permiso para que ARVIKO pueda abrir el instalador («instalar apps desconocidas»). */
    fun tienePermiso(c: Context): Boolean = Build.VERSION.SDK_INT < 26 || c.packageManager.canRequestPackageInstalls()

    /** Abre el ajuste de Android donde la persona permite (o no) que ARVIKO abra el instalador. */
    fun abrirPermiso(c: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        runCatching {
            c.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${c.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    /** Abre el instalador de Android con el APK ya comprobado. La persona toca «Instalar» (o «Cancelar»). */
    fun abrirInstalador(c: Context, apk: File) {
        val uri = androidx.core.content.FileProvider.getUriForFile(c, "${c.packageName}.actualizacion", apk)
        c.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
