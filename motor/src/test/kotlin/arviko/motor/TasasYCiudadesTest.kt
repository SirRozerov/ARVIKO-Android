package arviko.motor

import arviko.motor.tendencias.Ciudades
import arviko.motor.tendencias.PuntoPrecio
import arviko.motor.tendencias.Tasas
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Tasa de hoy, tendencias y ciudades (0.6). Datos inventados con la forma de los reales. */
class TasasYCiudadesTest {
    private fun p(dia: Long, v: Double, k: String) = PuntoPrecio(dia, v, k)

    @Test fun `la referencia es la mediana de anuncios distintos y quita los absurdos`() {
        val hoy = 100L
        val puntos = listOf(p(hoy, 960.0, "a"), p(hoy, 975.0, "b"), p(hoy, 980.0, "c"), p(hoy, 980.0, "d"), p(hoy, 990.0, "e"),
            p(hoy, 980.0, "a"), // el mismo anuncio repetido el mismo día cuenta una vez
            p(hoy, 98.0, "x"))  // «98»: error de tecleo, se ignora
        val r = assertNotNull(Tasas.referencia(puntos, hoy))
        assertEquals(980.0, r.mediana); assertEquals(5, r.anuncios); assertEquals(1, r.dias)
        assertEquals(960.0, r.minimo); assertEquals(990.0, r.maximo)
    }

    @Test fun `con pocos anuncios junta dias y sin suficientes no da cifra`() {
        val puntos = listOf(p(98, 950.0, "a"), p(98, 955.0, "b"), p(99, 960.0, "c"), p(100, 970.0, "d"), p(100, 975.0, "e"))
        val r = assertNotNull(Tasas.referencia(puntos, 100))
        assertEquals(3, r.dias); assertEquals(5, r.anuncios); assertEquals(960.0, r.mediana)
        assertNull(Tasas.referencia(puntos.drop(1), 100))
    }

    @Test fun `hoy y antes para la flecha y la serie del grafico`() {
        val puntos = (0 until 5).flatMap { k -> listOf(p(99, 950.0 + k, "a$k"), p(100, 980.0 + k, "b$k")) }
        val (hoy, antes) = Tasas.hoyYAntes(puntos, 100)
        assertEquals(982.0, hoy!!.mediana); assertEquals(952.0, antes!!.mediana)
        assertTrue(Tasas.cambio(antes.mediana, hoy.mediana)!! > 3.0)
        assertEquals(listOf(98L to null, 99L to 952.0, 100L to 982.0), Tasas.serie(puntos, 98, 100))
    }

    @Test fun `la ciudad se sugiere por el nombre del grupo`() {
        assertEquals("Colón", Ciudades.sugerir("💥 Ofertas de Colón 🍕🧀🍗🎂 👕 🖥 🏡💥"))
        assertEquals("Colón", Ciudades.sugerir("La Tiendita de Colón"))
        assertEquals("Sagua la Grande", Ciudades.sugerir("Compra y venta Sagua la Grande"))
        assertEquals("Santiago de Cuba", Ciudades.sugerir("Revolico Santiago de Cuba"))
        assertNull(Ciudades.sugerir("Ventas Playa Linda")) // «Playa» suelto es una palabra corriente
        assertNull(Ciudades.sugerir("Grupo de ofertas"))
        assertEquals(listOf("Cárdenas"), Ciudades.buscar("cardenas"))
    }
}

/** Tendencias solo de lo comparable (decisión del proyecto, 3 dic 2026). */
class ComparablesTest {
    @Test fun `zapatillas y telefonos no tienen tendencia, pollo y divisas si`() {
        val lex = arviko.motor.normalizacion.Lexico.PREDETERMINADO
        fun cat(p: String) = lex.entradas.firstOrNull { it.canonico == p }?.categoria
        kotlin.test.assertTrue(arviko.motor.tendencias.Comparables.esComparable(cat("pollo"), "pollo"))
        kotlin.test.assertTrue(arviko.motor.tendencias.Comparables.esComparable("divisas", "usd"))
        kotlin.test.assertTrue(lex.entradas.filter { it.categoria in setOf("ropa_calzado", "telefonia", "electrodomesticos") }
            .none { arviko.motor.tendencias.Comparables.esComparable(it.categoria, it.canonico) })
    }
}
