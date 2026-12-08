package arviko.app

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * Bloqueo de la app con PIN (y huella, si se activa). El PIN no se guarda: solo su huella PBKDF2
 * con sal. Tras 5 fallos, cada intento espera más (30 s, 60 s…). Se bloquea al abrir y al volver
 * después de [MINUTOS_GRACIA] minutos fuera. Decisión del proyecto (etapa 3, 3 dic 2026).
 */
class Bloqueo(private val contexto: Context) {
    private val prefs = contexto.getSharedPreferences("seguridad", Context.MODE_PRIVATE)

    val activo get() = prefs.contains("pin_huella")
    var conHuella: Boolean
        get() = prefs.getBoolean("huella", false)
        set(v) { prefs.edit().putBoolean("huella", v).apply() }

    /** true mientras la app está tapada por la pantalla del PIN. */
    var bloqueada by mutableStateOf(activo)
        private set
    private var salioEn = 0L

    fun alSalir() { salioEn = System.currentTimeMillis() }
    fun alVolver() {
        if (activo && salioEn > 0 && System.currentTimeMillis() - salioEn > MINUTOS_GRACIA * 60_000L) bloqueada = true
    }

    /** Segundos que faltan para poder intentar otra vez (0 = ya se puede). */
    fun espera(): Long {
        val fallos = prefs.getInt("fallos", 0)
        if (fallos < 5) return 0
        val total = 30L shl ((fallos - 5).coerceAtMost(6))
        return esperaRestante(total, prefs.getLong("ultimo_fallo", 0), System.currentTimeMillis(),
            prefs.getLong("ultimo_fallo_mono", -1), android.os.SystemClock.elapsedRealtime())
    }

    fun comprobar(pin: String): Boolean {
        if (espera() > 0) return false
        val sal = prefs.getString("pin_sal", null)?.let { android.util.Base64.decode(it, android.util.Base64.NO_WRAP) } ?: return false
        val guardada = prefs.getString("pin_huella", null)?.let { android.util.Base64.decode(it, android.util.Base64.NO_WRAP) } ?: return false
        val ok = MessageDigest.isEqual(derivar(pin, sal), guardada)
        if (ok) { prefs.edit().putInt("fallos", 0).apply(); bloqueada = false }
        else prefs.edit().putInt("fallos", prefs.getInt("fallos", 0) + 1).putLong("ultimo_fallo", System.currentTimeMillis())
            .putLong("ultimo_fallo_mono", android.os.SystemClock.elapsedRealtime()).apply()
        return ok
    }

    /** Desbloqueo con la huella (la comprobó el sistema). */
    fun desbloquearConHuella() { prefs.edit().putInt("fallos", 0).apply(); bloqueada = false }

    /** Solo guarda un PIN válido (4 a 8 cifras); devuelve si lo guardó. */
    fun ponerPin(pin: String): Boolean {
        if (!valido(pin)) return false
        val sal = ByteArray(16).also { SecureRandom().nextBytes(it) }
        prefs.edit()
            .putString("pin_sal", android.util.Base64.encodeToString(sal, android.util.Base64.NO_WRAP))
            .putString("pin_huella", android.util.Base64.encodeToString(derivar(pin, sal), android.util.Base64.NO_WRAP))
            .putInt("fallos", 0).commit()
        // El widget deja de mostrar la tasa en cuanto hay PIN.
        WidgetTasa.refrescar(contexto, forzar = true)
        return true
    }

    fun quitarPin() {
        prefs.edit().remove("pin_sal").remove("pin_huella").remove("huella").putInt("fallos", 0).commit(); bloqueada = false
        WidgetTasa.refrescar(contexto, forzar = true)
    }

    private fun derivar(pin: String, sal: ByteArray): ByteArray =
        SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(PBEKeySpec(pin.toCharArray(), sal, 120_000, 256)).encoded

    companion object {
        const val MINUTOS_GRACIA = 1
        fun valido(pin: String) = pin.length in 4..8 && pin.all(Char::isDigit)

        /**
         * Segundos de espera que quedan tras un fallo (auditoría de seguridad, A-3). No basta el reloj del
         * teléfono: si se adelanta la hora, la espera desaparecería. Se usa también el tiempo desde el
         * arranque ([monoAhora], que no se puede cambiar) y manda el mayor de los dos. Si el reloj va hacia
         * atrás respecto al fallo, se cuenta la espera entera.
         * @param mono tiempo desde el arranque en el fallo (-1 si no se guardó: versiones anteriores).
         */
        fun esperaRestante(totalSeg: Long, fallo: Long, ahora: Long, mono: Long, monoAhora: Long): Long {
            val ms = totalSeg * 1000
            val porReloj = if (ahora < fallo) ms else fallo + ms - ahora
            // Si monoAhora < mono, el teléfono se reinició: solo queda el reloj.
            val porArranque = if (mono >= 0 && monoAhora >= mono) mono + ms - monoAhora else 0
            return (maxOf(porReloj, porArranque) / 1000).coerceAtLeast(0)
        }
    }
}
