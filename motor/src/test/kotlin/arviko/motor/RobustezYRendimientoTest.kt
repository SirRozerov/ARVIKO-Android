package arviko.motor

import arviko.motor.busqueda.MotorBusqueda
import arviko.motor.extraccion.ExtractorOfertas
import arviko.motor.modelo.Publicacion
import arviko.motor.normalizacion.Texto
import kotlin.system.measureTimeMillis
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RobustezYRendimientoTest {
    private val ex = ExtractorOfertas()

    @Test fun `entradas extranas no rompen el extractor`() {
        val raros = listOf("", " ", "\n\n\n", "$$$", "1", "0 cup", "-500 cup", "∞", "🔥".repeat(500),
            "a".repeat(10_000), "1".repeat(300), "Arroz " + "5 kg ".repeat(200), "<script>alert(1)</script> arroz 100 cup",
            "'; DROP TABLE ofertas; -- arroz 100 cup", "\u0000\u0001 aceite 1 l 950 cup")
        for (t in raros) {
            val e = ex.extraer(Publicacion("r", "g", null, t))
            // No basta con no lanzar: los datos que salgan tienen que ser coherentes.
            for (o in e.ofertas) {
                o.precio?.let { assertTrue(it.valor > 0 && it.valor.isFinite(), "precio inválido en «${t.take(40)}»") }
                o.cantidad?.let { assertTrue(it.valorBase > 0 && it.valorBase.isFinite(), "cantidad inválida en «${t.take(40)}»") }
                o.precioUnitario?.let { assertTrue(it.isFinite() && it > 0) }
                assertTrue(o.textoSegmento.length <= t.length * 2 + 10)
            }
            if (Texto.normalizar(t).isEmpty()) assertEquals(listOf("publicación vacía"), e.avisos, "«${t.take(20)}»")
        }
        assertNull(ex.extraerTexto("1".repeat(300))?.precio, "300 cifras seguidas no son un precio")
        assertEquals(950.0, ex.extraerTexto("\u0000\u0001 aceite 1 l 950 cup")?.precio?.valor)
    }

    @Test fun `cero y negativos no son precio`() {
        assertEquals(null, ex.extraerTexto("Arroz 0 cup")?.precio)
    }

    @Test fun `el texto con inyeccion se trata como dato`() {
        val o = ex.extraerTexto("'; DROP TABLE ofertas; -- arroz 100 cup")!!
        assertEquals("arroz", o.producto)
        assertEquals(100.0, o.precio?.valor)
    }

    @Test fun `indexar y buscar 5000 publicaciones en tiempo razonable`() {
        val productos = listOf("Arroz", "Pollo entero", "Aceite", "Frijoles negros", "Azucar", "Detergente", "Huevos carton de 30")
        val unidades = listOf("1 lb", "5 kg", "1 L", "1 kg", "")
        val motor = MotorBusqueda()
        val msIndexar = measureTimeMillis {
            for (i in 0 until 5000) {
                val texto = "${productos[i % productos.size]} ${unidades[i % unidades.size]} a ${100 + i % 900} cup, disponible"
                motor.indexar(Publicacion("P$i", "Grupo ${i % 12}", CorpusFicticio.HOY.minusDays((i % 30).toLong()), texto))
            }
        }
        val msBuscar = measureTimeMillis { repeat(50) { motor.buscar("arroz hasta 500 cup") } }
        println("RENDIMIENTO: indexar 5000 = ${msIndexar} ms; 50 búsquedas = ${msBuscar} ms")
        assertEquals(5000, motor.tamano)
        // Umbrales holgados para un i5 de 8 GB; sirven para detectar regresiones graves.
        assertTrue(msIndexar < 30_000, "indexar tardó $msIndexar ms")
        assertTrue(msBuscar < 15_000, "buscar tardó $msBuscar ms")
    }
}
