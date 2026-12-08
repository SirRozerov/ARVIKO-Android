package arviko.motor

import arviko.motor.extraccion.ExtractorOfertas
import arviko.motor.modelo.Oferta
import arviko.motor.modelo.Publicacion
import arviko.motor.modelo.UnidadBase
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * Precios de pollo absurdos en la prueba real de la 0.3 (2 dic 2026): «sazón de pollo
 * $75 c/u» salía como pollo a 75, «por libra» no se leía como
 * precio por libra y «pollo… muslos» se tomaba como combo. Los cuatro primeros ejemplos
 * son precios reales de anuncios; el resto imita los patrones sin copiar mensajes.
 */
class PreciosPolloTest {
    private val ex = ExtractorOfertas()
    private fun una(t: String): Oferta = ex.extraer(Publicacion("p", "g", CorpusFicticio.HOY, t)).ofertas.single()
    private fun porLibra(o: Oferta): Double = o.precioUnitario!! * 0.45359237

    // --- Cuatro anuncios reales ---------------------------------------------------
    @Test fun `paquete sellado de 9 a 10 muslos en 4500`() {
        val o = una("Paquete de pollo sellado que trae entre 9 y 10 muslos en 4500.")
        assertEquals("muslo de pollo", o.producto)
        assertEquals(4500.0, o.precio!!.valor)
        assertFalse(o.esCombo)
    }

    @Test fun `jaba de 4 muslos grandes en 2400`() {
        val o = una("Jabas de pollo traen 4 muslos grandes en (2400)")
        assertEquals("muslo de pollo", o.producto)
        assertEquals(2400.0, o.precio!!.valor)
        assertEquals(UnidadBase.UNIDAD, o.cantidad!!.unidadBase)
        assertEquals(4.0, o.cantidad!!.valorBase)
        assertEquals(600.0, o.precioUnitario!!, 0.01)
    }

    @Test fun `jaba de 5 lb de muslos y contramuslos en 4700`() {
        val o = una("Jabas de pollo de 5lbs de muslos y contramuslos grandes en \$4700.")
        assertEquals("muslo y contramuslo de pollo", o.producto)
        assertFalse(o.esCombo)
        assertEquals(4700.0, o.precio!!.valor)
        assertEquals(940.0, porLibra(o), 0.01)
    }

    @Test fun `pollo 10 lb de muslo a 9400`() {
        val o = una("Pollo 10 lb murlo a 9400")
        assertEquals("muslo de pollo", o.producto)
        assertFalse(o.esCombo)
        assertEquals(9400.0, o.precio!!.valor)
        assertEquals(940.0, porLibra(o), 0.01)
    }

    // --- Lo que daba precios absurdos -------------------------------------------------
    @Test fun `la sazon de pollo no es pollo`() {
        val o = una("💠 Sazones (verde, naranja y sazón de pollo)__\$80 c/u")
        assertEquals("sazon", o.producto)
        assertEquals(80.0, o.precio!!.valor)
    }

    @Test fun `sazon con adjetivo antes de pollo tampoco es pollo ni combo`() {
        val o = una("💠 Sazones (verde y sazón tropical de pollo)__\$90 c/u")
        assertEquals("sazon", o.producto)
        assertFalse(o.esCombo)
        assertEquals("picadillo", una("Picadillo condimentado a 850").producto)
    }

    @Test fun `por libra antes del precio es precio por libra`() {
        val o = una("💠Muslos de pollo por libra__\$1100")
        assertEquals("muslo de pollo", o.producto)
        assertEquals(1100.0, porLibra(o), 0.01)
        val p = una("💠 Picadillo de pollo por libra__\$700")
        assertEquals("picadillo", p.producto)
        assertEquals(700.0, porLibra(p), 0.01)
        val j = una("💠 Jamón de pollo y cerdo x libra__\$1450")
        assertEquals("jamon", j.producto)
        assertEquals(1450.0, porLibra(j), 0.01)
    }

    @Test fun `a 870 la libra manda aunque el paquete sea de 10 lb`() {
        val o = una("Pollo en cajas, 3 paquetes de 10lb a 870 la libra")
        assertEquals(870.0, o.precio!!.valor)
        assertEquals(870.0, porLibra(o), 0.01)
    }

    @Test fun `paquete de croqueticas que trae 20 es de croquetas`() {
        val o = una("Paquete de croqueticas de pollo traen 20 en (700)")
        assertEquals("croquetas", o.producto)
        assertEquals(20.0, o.cantidad!!.valorBase)
        assertEquals(35.0, o.precioUnitario!!, 0.01)
    }

    @Test fun `de 10 a 11 muslos es un recuento, no el precio`() {
        val o = una("Paquete de pollo, trae de 10 a 12 muslos-4600")
        assertEquals("muslo de pollo", o.producto)
        assertEquals(4600.0, o.precio!!.valor)
    }

    @Test fun `zelle es dolares y la sopita de pollo es sopa`() {
        val o = una("Paquete de pollo (10 libras): 14 zelle")
        assertEquals(arviko.motor.modelo.Moneda.USD, o.precio!!.moneda)
        assertEquals("sopas", una("Sopita instantánea de pollo 260").producto)
        assertTrue(ex.extraer(Publicacion("p", "g", CorpusFicticio.HOY, "Juego de chupitos en 2400 traen 6")).ofertas.none { it.producto == "sazon" })
    }

    @Test fun `dosis y pulgadas no son precios`() {
        assertEquals(null, una("Loratadina 10 mg").precio)
        assertEquals(null, una("TV 32″ a 55″ pulgadas").precio)
        assertEquals(450.0, una("Enalapril 20 mg 450 cup").precio!!.valor)
    }

    @Test fun `preparados de pollo no son pollo`() {
        assertEquals("albondigas", una("Paquete de albóndigas de pollo en (980)").producto)
        assertEquals("nuggets", una("Nuggets de pollo 900 cup").producto)
        assertEquals("higado", una("Hígado de pollo (1kg) 1600").producto)
    }

    @Test fun `productos distintos con su precio no se fusionan`() {
        val os = ex.extraer(Publicacion("p", "g", CorpusFicticio.HOY, "Pollo entero 3000 cup, pechuga de pollo 2500 cup")).ofertas
        assertEquals(setOf("pollo", "pechuga de pollo"), os.map { it.productoBase }.toSet())
    }

    @Test fun `salon no se corrige a sazon`() {
        val os = ex.extraer(Publicacion("p", "g", CorpusFicticio.HOY, "Alquilo salon para fiestas 5000 cup")).ofertas
        assertTrue(os.none { it.producto == "sazon" })
        assertNotNull(os)
    }
}
