package arviko.motor

import arviko.motor.extraccion.ExtractorOfertas
import arviko.motor.extraccion.Fechas
import arviko.motor.modelo.Disponibilidad
import arviko.motor.modelo.Publicacion
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MultiproductoYFechasTest {
    private val ex = ExtractorOfertas()
    private fun pub(t: String) = Publicacion("p", "g", CorpusFicticio.HOY, t)

    @Test fun `una linea por producto genera una oferta por linea`() {
        val e = ex.extraer(pub("🔥 Ofertas de hoy 🔥\n• Arroz 5 kg 3000 cup\n• Aceite 1 L 950 cup\n• Frijoles negros 1 lb 250 cup"))
        assertEquals(listOf("arroz", "aceite", "frijoles negro"), e.ofertas.map { it.producto })
        assertEquals(listOf(3000.0, 950.0, 250.0), e.ofertas.map { it.precio?.valor })
        assertTrue(e.esMultiproducto)
    }

    @Test fun `linea sin producto se une a la anterior`() {
        val e = ex.extraer(pub("Pollo entero disponible\n5 lb x 2500 CUP"))
        assertEquals(1, e.ofertas.size)
        assertEquals(2500.0, e.ofertas[0].precio?.valor)
        assertEquals(2.268, e.ofertas[0].cantidad!!.valorBase, 0.001)
    }

    @Test fun `varios productos en una misma linea con precios se separan`() {
        val e = ex.extraer(pub("Arroz 1 lb a 120 cup y frijoles 1 lb a 300 cup"))
        assertEquals(listOf("arroz", "frijoles"), e.ofertas.map { it.producto })
        assertEquals(listOf(120.0, 300.0), e.ofertas.map { it.precio?.valor })
    }

    @Test fun `varios productos sin precios separados quedan en una oferta`() {
        val e = ex.extraer(pub("Hay pollo y arroz, pregunten"))
        assertEquals(1, e.ofertas.size)
        assertEquals("pollo", e.ofertas[0].producto)
    }

    @Test fun `la disponibilidad de la cabecera se aplica a cada linea sin la suya`() {
        val e = ex.extraer(pub("Todo disponible:\nArroz 5 kg 3000 cup\nAceite 1 L 950 cup agotado"))
        // Antes de la auditoría de calidad esta prueba aceptaba cualquiera de los dos valores
        // y ocultaba un defecto: el arroz salía NO_DISPONIBLE por el «agotado» del aceite.
        assertEquals(listOf(Disponibilidad.DISPONIBLE, Disponibilidad.NO_DISPONIBLE), e.ofertas.map { it.disponibilidad })
    }

    @Test fun `mensaje incompleto - solo producto`() {
        val r = ex.extraerTexto("aceite")!!
        assertEquals("aceite", r.producto)
        assertNull(r.precio); assertNull(r.cantidad)
        assertTrue("sin cantidad declarada" in r.avisos && "sin precio declarado" in r.avisos)
    }

    // --- Fechas -----------------------------------------------------------------
    private val ref = LocalDate.of(2026, 12, 2)

    @Test fun `dd mm se asume por convencion local`() {
        val f = Fechas.buscar("entrega 5/12", ref).single()
        assertEquals(LocalDate.of(2026, 12, 5), f.fecha)
        assertEquals(false, f.ambigua)
    }

    @Test fun `formato que solo encaja como mm dd se marca ambiguo`() {
        val f = Fechas.buscar("valido 12/25", ref).single()
        assertEquals(LocalDate.of(2026, 12, 25), f.fecha)
        assertEquals(true, f.ambigua)
    }

    @Test fun `fecha imposible no se inventa`() {
        val f = Fechas.buscar("hasta 31/02", ref).single()
        assertNull(f.fecha)
        assertTrue(f.ambigua)
    }

    @Test fun `sin anio en enero desde diciembre pasa al anio siguiente`() {
        assertEquals(LocalDate.of(2027, 1, 5), Fechas.buscar("llega el 5/1", ref).single().fecha)
    }

    @Test fun `fechas relativas y con mes escrito`() {
        val fs = Fechas.buscar("hoy no, manana si; tambien el 24 de diciembre", ref)
        assertEquals(listOf(ref, ref.plusDays(1), LocalDate.of(2026, 12, 24)), fs.map { it.fecha })
    }

    @Test fun `solo dia queda ambiguo`() {
        val f = Fechas.buscar("disponible hasta el 15", ref).single()
        assertEquals(LocalDate.of(2026, 12, 15), f.fecha)
        assertTrue(f.ambigua)
    }

    @Test fun `anio de dos cifras e ISO`() {
        assertEquals(LocalDate.of(2026, 12, 7), Fechas.buscar("7/12/26", ref).single().fecha)
        assertEquals(LocalDate.of(2026, 11, 30), Fechas.buscar("2026-11-30", ref).single().fecha)
    }
}
