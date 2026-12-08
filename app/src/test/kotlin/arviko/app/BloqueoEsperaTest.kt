package arviko.app

import org.junit.Assert.assertEquals
import org.junit.Test

/** Espera tras fallos del PIN: no se salta cambiando la hora del teléfono (auditoría de seguridad, A-3). */
class BloqueoEsperaTest {
    private val fallo = 1_000_000_000L
    private val mono = 50_000L

    @Test fun sinCambiosDeHoraCuentaNormal() =
        assertEquals(20, Bloqueo.esperaRestante(30, fallo, fallo + 10_000, mono, mono + 10_000))

    @Test fun adelantarLaHoraNoQuitaLaEspera() =
        assertEquals(20, Bloqueo.esperaRestante(30, fallo, fallo + 86_400_000, mono, mono + 10_000))

    @Test fun atrasarLaHoraCuentaLaEsperaEntera() =
        assertEquals(30, Bloqueo.esperaRestante(30, fallo, fallo - 5_000, mono, mono + 29_000))

    @Test fun trasReiniciarSeUsaElReloj() =
        assertEquals(15, Bloqueo.esperaRestante(30, fallo, fallo + 15_000, mono, 1_000))

    @Test fun versionesAnterioresSinTiempoDeArranque() =
        assertEquals(0, Bloqueo.esperaRestante(30, fallo, fallo + 40_000, -1, 5_000))

    @Test fun pasadoElTiempoNoHayEspera() =
        assertEquals(0, Bloqueo.esperaRestante(30, fallo, fallo + 31_000, mono, mono + 31_000))
}
