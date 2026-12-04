package arviko.app.telegram

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import arviko.app.ArvikoApp
import java.util.concurrent.TimeUnit

/**
 * Opcional y apagada de fábrica: cada 3 horas, con internet y batería suficiente, lee lo nuevo
 * de los grupos elegidos y avisa de las alertas que se cumplan. Android decide el momento exacto
 * (puede retrasarla para ahorrar batería). Decisión del proyecto (3 dic 2026).
 */
class RevisionPeriodica(contexto: Context, parametros: WorkerParameters) : CoroutineWorker(contexto, parametros) {
    override suspend fun doWork(): Result {
        val app = applicationContext as ArvikoApp
        return if (Telegram.leerSinPantalla(app)) Result.success() else Result.retry()
    }

    companion object {
        private const val NOMBRE = "revision-telegram"

        fun programar(c: Context, activa: Boolean) {
            val wm = WorkManager.getInstance(c)
            if (!activa) { wm.cancelUniqueWork(NOMBRE); return }
            val pedido = PeriodicWorkRequestBuilder<RevisionPeriodica>(3, TimeUnit.HOURS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).setRequiresBatteryNotLow(true).build())
                .build()
            wm.enqueueUniquePeriodicWork(NOMBRE, ExistingPeriodicWorkPolicy.KEEP, pedido)
        }
    }
}
