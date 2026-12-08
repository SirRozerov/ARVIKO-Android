package arviko.motor

import arviko.motor.reglas.Detalle
import arviko.motor.reglas.PrecioCasa
import arviko.motor.reglas.PrecioEnCasa
import arviko.motor.reglas.TipoDetalle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PrecioEnCasaTest {
    private fun dom(t: String, c: String? = null) = listOf(Detalle(TipoDetalle.DOMICILIO, t, c))

    @Test fun sumaElDomicilioConCosto() =
        assertEquals(PrecioCasa(3500.0, 500.0, false), PrecioEnCasa.calcular(3000.0, "CUP", dom("Domicilio con costo (500)")))

    @Test fun domicilioGratisEsElMismoPrecio() =
        assertEquals(PrecioCasa(3000.0, 0.0, true), PrecioEnCasa.calcular(3000.0, null, dom("Domicilio gratis", "a partir de 5 lb")))

    @Test fun sinCifraOEnDolaresNoSeCalcula() {
        assertNull(PrecioEnCasa.calcular(3000.0, "CUP", dom("Domicilio con costo")))
        assertNull(PrecioEnCasa.calcular(3000.0, "CUP", dom("Hace domicilio")))
        assertNull(PrecioEnCasa.calcular(30.0, "USD", dom("Domicilio con costo (500)")))
        assertNull(PrecioEnCasa.calcular(3000.0, "CUP", emptyList()))
    }
}
