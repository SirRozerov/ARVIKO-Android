package arviko.motor

import arviko.motor.extraccion.ExtractorOfertas
import arviko.motor.modelo.Publicacion
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Léxico ampliado con los artículos más frecuentes de la prueba real (2 dic 2026). */
class LexicoAmpliadoTest {
    private val ex = ExtractorOfertas()
    private fun o(t: String) = ex.extraer(Publicacion("p", "g", CorpusFicticio.HOY, t)).ofertas.first()

    @Test fun `articulos frecuentes que antes no se reconocian`() {
        for ((t, esperado) in listOf(
            "Vinagre 1 L 450 cup" to "vinagre", "Gel de baño 800" to "gel de baño", "Mortadela 500g 1800" to "mortadela",
            "Mortadella confidence 1500" to "mortadela", "Vino seco 500" to "vino seco", "Zapatillas negras 4500" to "zapatillas",
            "Jaba de culeros adulto 7500" to "culeros adulto", "Toallitas húmedas 600" to "toallitas humedas",
            "Crema peinadora 3000" to "crema de peinar", "Zumo de limón 500" to "zumo", "Panel solar 160 usd" to "panel solar",
            "Prueba de embarazo 400" to "prueba de embarazo", "Moco de gorila 900" to "gel fijador", "Ácido fólico 350" to "acido folico",
        )) assertEquals(esperado, o(t).producto, t)
    }

    @Test fun `medicamentos del lexico se marcan siempre y los controlados aparte`() {
        val a = o("Amoxilina 500 750")
        assertEquals("amoxicilina", a.producto); assertTrue(a.esMedicamento); assertFalse(a.medicamentoControlado)
        val d = o("Diazepan 10 900")
        assertEquals("diazepam", d.producto); assertTrue(d.medicamentoControlado)
        assertEquals("dipirona", o("Duralgina 300").producto)
    }

    @Test fun `insumos medicos no son medicamentos`() {
        val j = o("Jeringuillas de 5 ml 50")
        assertEquals("jeringuillas", j.producto); assertEquals("insumos_medicos", j.categoria); assertFalse(j.esMedicamento)
    }

    @Test fun `palabras comunes no se corrigen hacia productos nuevos`() {
        assertEquals("champu sin sal", o("Juego de shampoo sin sal 5500").producto)
        assertEquals(3000.0, o("Calle 5 entre 2 y 4. Arroz 5 kg 3000 cup").precio?.valor)
        assertEquals("arroz", o("'; DROP TABLE ofertas; -- arroz 100 cup").producto)
        assertEquals("pechuga de pollo", o("Pechuga 2 kg x 3600 cup, ventas al por mayor").producto)
    }

    @Test fun `segunda ampliacion - marcas de cremas, farmacos de marca y articulos`() {
        for ((t, esperado) in listOf(
            "Xtra care 532ml 2500" to "crema de piel", "Natural wonder 1600" to "crema de piel", "Panel Longi 160 usd" to "panel solar",
            "Garbanzos 1 lb 300" to "garbanzos", "Breaker 63 amp 1200" to "interruptor", "Sonda rectal 300" to "sondas",
        )) assertEquals(esperado, o(t).producto, t)
        val m = o("Metocorbamol 750")
        assertEquals("metocarbamol", m.producto); assertTrue(m.esMedicamento)
        assertTrue(o("Warfarina 5 mg 400").esMedicamento)
        assertEquals("pastillas anticonceptivas", o("Pastilla del día después 700").producto)
    }

    @Test fun `memoria en las especificaciones de un telefono no es otro producto`() {
        val t = o("Celular Samsung 128 GB de memoria 180 usd")
        assertEquals("telefono", t.producto); assertFalse(t.esCombo)
    }
}
