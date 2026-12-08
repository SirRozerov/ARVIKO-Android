package arviko.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import arviko.datos.EstadoActualizacion
import java.util.concurrent.TimeUnit

/**
 * Aviso de versión nueva: cada [HORAS_ENTRE_COMPROBACIONES] horas, con internet, pregunta a la lista pública de versiones
 * de GitHub si hay una más nueva y, si la hay, lo avisa una sola vez por versión. Se apaga en
 * Ajustes → Acerca de. No envía ningún dato del usuario (ver [comprobarActualizacion]).
 * Decisión del proyecto (4 dic 2026).
 */
class AvisoVersion(contexto: Context, parametros: WorkerParameters) : CoroutineWorker(contexto, parametros) {
    override suspend fun doWork(): Result {
        val app = applicationContext as ArvikoApp
        if (!app.ajustes.avisoVersion) return Result.success()
        val instalada = runCatching { app.packageManager.getPackageInfo(app.packageName, 0).versionName }.getOrNull() ?: return Result.success()
        return when (val e = comprobarActualizacion(instalada)) {
            is EstadoActualizacion.Nueva -> {
                // Lo guarda para el aviso en pantalla al abrir la app (sin volver a preguntar a GitHub enseguida).
                app.ajustes.versionPendiente = e.version; app.ajustes.enlacePendiente = e.enlace
                app.ajustes.ultimaComprobacionVersion = System.currentTimeMillis() / 1000
                if (app.ajustes.versionAvisada != e.version) {
                    avisar(app, e.version)
                    app.ajustes.versionAvisada = e.version
                }
                Result.success()
            }
            EstadoActualizacion.AlDia -> {
                app.ajustes.versionPendiente = null
                app.ajustes.ultimaComprobacionVersion = System.currentTimeMillis() / 1000
                Result.success()
            }
            // Sin conexión: se vuelve a intentar en la próxima vuelta (no se reintenta en bucle).
            is EstadoActualizacion.NoSePudo -> Result.success()
        }
    }

    companion object {
        /** Extra de la notificación: versión que se abre en «Descargar la versión nueva». */
        const val EXTRA_ACTUALIZAR = "arviko.actualizar"
        /** Horas entre preguntas a GitHub: una versión nueva se ve el mismo día (5 dic 2026). Cada pregunta son pocos KB. */
        const val HORAS_ENTRE_COMPROBACIONES = 6L
        private const val NOMBRE = "aviso-version-6h"
        private const val CANAL = "versiones"

        fun programar(c: Context, activo: Boolean) {
            val wm = WorkManager.getInstance(c)
            // El trabajo diario de versiones anteriores se cambia por el de cada 6 horas.
            wm.cancelUniqueWork("aviso-version")
            if (!activo) { wm.cancelUniqueWork(NOMBRE); return }
            val pedido = PeriodicWorkRequestBuilder<AvisoVersion>(HORAS_ENTRE_COMPROBACIONES, TimeUnit.HOURS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            wm.enqueueUniquePeriodicWork(NOMBRE, ExistingPeriodicWorkPolicy.KEEP, pedido)
        }

        private fun avisar(c: Context, version: String) {
            if (!Notificaciones.permitidas(c)) return
            runCatching {
                val nm = c.getSystemService(NotificationManager::class.java)
                if (Build.VERSION.SDK_INT >= 26 && nm.getNotificationChannel(CANAL) == null)
                    nm.createNotificationChannel(NotificationChannel(CANAL, "Versiones nuevas", NotificationManager.IMPORTANCE_LOW))
                // Abre ARVIKO directo en «Descargar la versión nueva» (0.20, decisión de Roz: nada de GitHub).
                // La app no descarga nada sola: el navegador baja el archivo cuando la persona toca «Descargar».
                val abrir = Intent(c, MainActivity::class.java).putExtra(EXTRA_ACTUALIZAR, version)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                val pi = PendingIntent.getActivity(c, 7, abrir, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
                @Suppress("DEPRECATION")
                val b = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(c, CANAL) else Notification.Builder(c)
                nm.notify(900, b.setSmallIcon(R.drawable.ic_notificacion).setColor(0xFF0A6CFF.toInt())
                    .setContentTitle("Hay una versión nueva de ARVIKO")
                    .setContentText("Versión $version. Toca para descargarla.")
                    .setAutoCancel(true).setContentIntent(pi).build())
            }
        }
    }
}

/**
 * Una sola petición HTTPS GET a la lista pública de lanzamientos de GitHub. Sin tokens, sin
 * cookies y sin datos del usuario (solo un User-Agent genérico, que GitHub exige).
 */
fun comprobarActualizacion(instalada: String): EstadoActualizacion = try {
    val (codigo, cuerpo) = pedirLanzamientos()
    arviko.datos.Actualizaciones.interpretar(codigo, cuerpo, instalada)
} catch (e: java.io.IOException) {
    EstadoActualizacion.NoSePudo("sin conexión o GitHub no responde")
}

/** GET a la lista pública de versiones de GitHub: (código HTTP, cuerpo o null). Sin datos del usuario. */
internal fun pedirLanzamientos(): Pair<Int, String?> {
    val c = java.net.URL(arviko.datos.Actualizaciones.URL_API).openConnection() as javax.net.ssl.HttpsURLConnection
    c.requestMethod = "GET"
    c.connectTimeout = 10_000; c.readTimeout = 10_000
    c.useCaches = false
    c.setRequestProperty("Accept", "application/vnd.github+json")
    c.setRequestProperty("User-Agent", "ARVIKO")
    try {
        val codigo = c.responseCode
        // Lectura con tope de tamaño: una respuesta enorme o malintencionada no agota la memoria.
        val cuerpo = if (codigo in 200..299) c.inputStream.use { entrada ->
            val max = arviko.datos.Actualizaciones.MAX_RESPUESTA
            val salida = java.io.ByteArrayOutputStream()
            val buf = ByteArray(8192)
            while (salida.size() <= max) { val n = entrada.read(buf); if (n < 0) break; salida.write(buf, 0, n) }
            if (salida.size() > max) null else salida.toString("UTF-8")
        } else null
        return codigo to cuerpo
    } finally { c.disconnect() }
}
