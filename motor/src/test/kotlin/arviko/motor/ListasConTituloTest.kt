package arviko.motor

import arviko.motor.extraccion.ExtractorOfertas
import arviko.motor.modelo.Publicacion
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Prueba real de la 0.6 (3 dic 2026): en listas de varias líneas, el título o una frase
 * que nombra el producto salía como oferta «Precio no indicado». Textos que imitan los reales.
 */
class ListasConTituloTest {
    private val ex = ExtractorOfertas()
    private fun ofertas(t: String) = ex.extraer(Publicacion("p", "g", CorpusFicticio.HOY, t)).ofertas

    @Test fun `una frase que nombra el pollo no es una oferta sin precio`() {
        val os = ofertas("""
            📢 OFERTAS DISPONIBLES 📢
            ⚠️OJO: LOS PRODUCTOS QUE SE VENDEN POR LIBRA (POLLO Y EMBUTIDOS) SE PESAN DELANTE DE USTED EN SU CASA.
            💠Paquete de Pollo de Muslos y Contramuslos (10lb)__${'$'}9300
            💠Muslos de pollo grandes por libra__${'$'}1050
            💠 Sazones (verde, naranja y sazón tropical de pollo)__${'$'}80 c/u
            🛵 DOMICILIO GRATIS
        """.trimIndent())
        assertTrue(os.all { it.precio != null }, os.toString())
        assertEquals(listOf("muslo y contramuslo de pollo" to 9300.0, "muslo de pollo" to 1050.0, "sazon" to 80.0), os.map { it.producto to it.precio!!.valor })
    }

    @Test fun `un titulo de seccion no es una oferta y cada linea tiene su precio con guion`() {
        val os = ofertas("""
            ✅Paquetes de pollo
            👉🏻10lbs muslos y contramuslos-9100
            👉🏻4lbs contramuslos-4100
            👉🏻Trae de 9 a 11 muslos-4400
            -Picadillo de pollo en 780 la libra con domicilio por 5 libras.
        """.trimIndent())
        assertEquals(listOf(9100.0, 4100.0, 4400.0, 780.0), os.map { it.precio!!.valor })
        // Los contramuslos son su propio producto desde la 0.18.1 (prueba real, 5 dic 2026).
        assertEquals(listOf("muslo y contramuslo de pollo", "contramuslo de pollo", "muslo de pollo", "picadillo"), os.map { it.producto })
    }

    @Test fun `una linea sin precio que dice si hay o no se conserva`() {
        val os = ofertas("Pollo 10 lb 9400 cup\nPollo 4 lb agotado")
        assertEquals(2, os.size)
    }

    @Test fun `una lista sin ningun precio no cambia`() {
        assertEquals(2, ofertas("Hay arroz\nHay aceite").size)
    }
}
