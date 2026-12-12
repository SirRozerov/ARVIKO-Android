package arviko.app

import android.app.ActivityManager
import android.content.Context
import android.os.Build

/**
 * Teléfonos modestos (0.22): poca memoria o sistema de 32 bits, como el Galaxy A04. En ellos ARVIKO
 * hace menos cosas a la vez (lee un grupo cada vez, en lotes más pequeños), espera a que se vea la
 * pantalla antes de cargar Telegram y reduce las animaciones si la persona no eligió otra cosa.
 */
object Gama {
    @Volatile var modesta = false
        private set

    fun detectar(c: Context) {
        modesta = runCatching {
            val am = c.getSystemService(ActivityManager::class.java)
            val memoria = ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }.totalMem
            am.isLowRamDevice || memoria < 3_500_000_000L || Build.SUPPORTED_64_BIT_ABIS.isEmpty()
        }.getOrDefault(false)
    }

    /** Lecturas de Telegram a la vez: 1 en teléfonos modestos, 2 en los demás. */
    val lecturasALaVez get() = if (modesta) 1 else 2
    /** Mensajes por transacción al guardar lo leído. */
    val loteGuardado get() = if (modesta) 150 else 300
}
