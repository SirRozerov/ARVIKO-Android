package arviko.motor

import arviko.motor.tendencias.BuenPrecio
import arviko.motor.tendencias.NivelPrecio
import arviko.motor.tendencias.PuntoPrecio
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class BuenPrecioTest {
    private fun vistos(vararg v: Double) = v.mapIndexed { i, x -> PuntoPrecio(100L + i, x, "a$i") }

    @Test fun conPocosAnunciosNoDiceNada() {
        assertNull(BuenPrecio.valorar(800.0, vistos(900.0, 950.0, 1000.0, 1000.0)))
    }

    @Test fun baratoNormalYCaro() {
        val v = vistos(900.0, 950.0, 1000.0, 1000.0, 1050.0, 1100.0)
        assertEquals(NivelPrecio.BARATO, BuenPrecio.valorar(800.0, v)!!.nivel)
        assertEquals(NivelPrecio.NORMAL, BuenPrecio.valorar(1000.0, v)!!.nivel)
        assertEquals(NivelPrecio.CARO, BuenPrecio.valorar(1250.0, v)!!.nivel)
    }

    @Test fun losAbsurdosNoCuentan() {
        // Un «10» mal leído no puede hacer que todo parezca caro.
        val r = BuenPrecio.valorar(1000.0, vistos(10.0, 950.0, 1000.0, 1000.0, 1050.0, 1100.0))
        assertEquals(5, r!!.anuncios)
        assertEquals(NivelPrecio.NORMAL, r.nivel)
    }
}
