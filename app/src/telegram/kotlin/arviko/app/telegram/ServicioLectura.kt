package arviko.app.telegram

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder

/**
 * Mantiene viva la lectura de Telegram aunque se salga de la app, con una notificación que
 * muestra el avance. No hace nada por sí mismo: la lectura la lleva [Telegram.lanzar].
 */
class ServicioLectura : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val n = notificacion(this, "Leyendo tus grupos de Telegram…", 0f)
        if (Build.VERSION.SDK_INT >= 29) startForeground(ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        else startForeground(ID, n)
        return START_NOT_STICKY
    }

    companion object {
        private const val ID = 7
        private const val CANAL = "lectura"

        fun iniciar(c: Context) {
            runCatching {
                val i = Intent(c, ServicioLectura::class.java)
                if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i) else c.startService(i)
            }
        }

        fun actualizar(c: Context, texto: String, avance: Float) {
            runCatching { c.getSystemService(NotificationManager::class.java).notify(ID, notificacion(c, texto, avance)) }
        }

        fun parar(c: Context) { runCatching { c.stopService(Intent(c, ServicioLectura::class.java)) } }

        private fun notificacion(c: Context, texto: String, avance: Float): Notification {
            val nm = c.getSystemService(NotificationManager::class.java)
            if (Build.VERSION.SDK_INT >= 26 && nm.getNotificationChannel(CANAL) == null)
                nm.createNotificationChannel(NotificationChannel(CANAL, "Lectura de grupos", NotificationManager.IMPORTANCE_LOW))
            val abrir = c.packageManager.getLaunchIntentForPackage(c.packageName)?.let {
                PendingIntent.getActivity(c, 0, it, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            }
            @Suppress("DEPRECATION")
            val b = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(c, CANAL) else Notification.Builder(c)
            return b.setSmallIcon(arviko.app.R.mipmap.ic_launcher)
                .setContentTitle("ARVIKO Shop · ${(avance * 100).toInt()} %")
                .setContentText(texto)
                .setProgress(100, (avance * 100).toInt(), false)
                .setOngoing(true).setOnlyAlertOnce(true)
                // Nombres de grupos solo con el teléfono desbloqueado.
                .setVisibility(Notification.VISIBILITY_PRIVATE)
                .setPublicVersion((if (Build.VERSION.SDK_INT >= 26) Notification.Builder(c, CANAL) else @Suppress("DEPRECATION") Notification.Builder(c)).setSmallIcon(arviko.app.R.mipmap.ic_launcher)
                    .setContentTitle("ARVIKO Shop").setContentText("Leyendo tus grupos…").build())
                .apply { if (abrir != null) setContentIntent(abrir) }
                .build()
        }
    }
}
