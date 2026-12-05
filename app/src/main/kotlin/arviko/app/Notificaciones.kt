package arviko.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build

/** Notificaciones locales de las alertas (búsquedas y precios). Nada sale del teléfono. */
object Notificaciones {
    private const val CANAL = "alertas"
    const val EXTRA_CONSULTA = "arviko.consulta"

    fun permitidas(c: Context) = Build.VERSION.SDK_INT < 33 ||
        c.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    /** @param consulta lo que se busca al tocar la notificación (null: solo abre la app). */
    fun mostrar(c: Context, id: Int, titulo: String, texto: String, consulta: String?) {
        if (!permitidas(c)) return
        runCatching {
            val nm = c.getSystemService(NotificationManager::class.java)
            if (Build.VERSION.SDK_INT >= 26 && nm.getNotificationChannel(CANAL) == null)
                nm.createNotificationChannel(NotificationChannel(CANAL, "Alertas de ofertas", NotificationManager.IMPORTANCE_DEFAULT))
            val abrir = Intent(c, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                if (consulta != null) putExtra(EXTRA_CONSULTA, consulta)
            }
            val pi = PendingIntent.getActivity(c, id, abrir, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            @Suppress("DEPRECATION")
            val b = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(c, CANAL) else Notification.Builder(c)
            // Con el teléfono bloqueado solo se ve «hay ofertas nuevas»: ni producto, ni precio, ni grupo
            // (auditoría de seguridad, P-1). Con PIN activado, tampoco se ven en la pantalla de bloqueo.
            @Suppress("DEPRECATION")
            val publica = (if (Build.VERSION.SDK_INT >= 26) Notification.Builder(c, CANAL) else Notification.Builder(c))
                .setSmallIcon(R.drawable.ic_notificacion).setColor(0xFF0A6CFF.toInt()).setContentTitle("ARVIKO Shop").setContentText("Hay ofertas nuevas para tus alertas").build()
            val conPin = (c.applicationContext as? ArvikoApp)?.bloqueo?.activo == true
            nm.notify(1000 + id, b.setSmallIcon(R.drawable.ic_notificacion).setColor(0xFF0A6CFF.toInt()).setContentTitle(titulo).setContentText(texto)
                .setStyle(Notification.BigTextStyle().bigText(texto)).setAutoCancel(true).setContentIntent(pi)
                .setVisibility(if (conPin) Notification.VISIBILITY_SECRET else Notification.VISIBILITY_PRIVATE)
                .setPublicVersion(publica).build())
        }
    }
}
