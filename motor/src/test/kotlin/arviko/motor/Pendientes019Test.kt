package arviko.motor

import arviko.motor.extraccion.ExtractorOfertas
import arviko.motor.extraccion.ModelosTelefono
import arviko.motor.modelo.Publicacion
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Segunda vuelta con datos reales (5 dic 2026): años leídos como precio y teléfonos sin modelo.
 * Los textos imitan los anuncios sin copiarlos.
 */
class Pendientes019Test {
    private val ex = ExtractorOfertas()
    private fun ofertas(t: String) = ex.extraer(Publicacion("p", "g", CorpusFicticio.HOY, t)).ofertas

    @Test fun `un anio no es un precio`() {
        assertNull(ofertas("Moto g play 2023").single().precio)
        assertNull(ofertas("Samsung j5 2015").single().precio)
        assertNull(ofertas("Motor de 3000w con sus accesorios nuevo 0 milla 2026").first().precio)
        assertEquals(2000.0, ofertas("Gorra champ 2022 gris 2000").single().precio!!.valor)
    }

    @Test fun `un anio con su precio deja el precio`() {
        val o = ofertas("Moto g power 2022 en 150 usd").single()
        assertEquals(150.0, o.precio!!.valor)
    }

    @Test fun `precios redondos de cuatro cifras siguen siendo precio`() {
        assertEquals(2000.0, ofertas("Aceite de girasol 1 litro 2000").single().precio!!.valor)
        assertEquals(2020.0, ofertas("Detergente 1 kg 2020").single().precio!!.valor)
        assertEquals(1990.0, ofertas("Jabon de bano 1990").single().precio!!.valor)
    }

    @Test fun `el modelo del telefono`() {
        assertEquals("samsung a15", ModelosTelefono.de("celular samsung a15 128 gb en 180 usd"))
        assertEquals("iphone 13 pro max", ModelosTelefono.de("iphone 13 pro max 256gb 600 usd"))
        assertEquals("moto g play", ModelosTelefono.de("moto g play 2023"))
        assertEquals("redmi note 12", ModelosTelefono.de("redmi note 12 nuevo"))
        assertEquals("tecno spark go 2", ModelosTelefono.de("tecno spark go 2 en su caja"))
        assertNull(ModelosTelefono.de("vendo telefono samsung 120 usd"))
        assertNull(ModelosTelefono.de("motos de gasolina 125cc"))
    }

    @Test fun `la oferta muestra el modelo`() {
        val o = ofertas("Vendo celular Samsung A15 en 180 USD").single()
        assertEquals("telefono samsung a15", o.producto)
        assertEquals("telefono", o.productoBase)
        assertEquals("telefono", ofertas("Vendo teléfono Samsung 120 usd").single().producto)
    }

    @Test fun `una pregunta por precios no es una oferta`() {
        for (t in listOf("precious de los frijoles negros", "Precios de los frijoles negros?", "A como el tosnastato?",
                "Holaaa le queda rosefin", "¿Tienen aceite?", "Alguien que tenga docenas de langostas por favor escribirme",
                "¿Cuánto cuesta el pollo?"))
            assertEquals(emptyList(), ofertas(t).map { it.producto }, t)
    }

    @Test fun `una venta con pregunta o con precio sigue siendo oferta`() {
        assertEquals(1, ofertas("¿Tienes hambre? Pizza familiar 1500").size)
        assertEquals(1, ofertas("Se vende arroz, ¿quién quiere?").size)
        assertEquals(1, ofertas("Frijoles negros 1 lb 300").size)
    }

    @Test fun `la propaganda en ingles no es una oferta`() {
        assertEquals(0, ofertas("Banned pack is exposed\nGrab the secret link to binge today").size)
    }

    @Test fun `cuarta vuelta con datos reales`() {
        assertEquals(950.0, ofertas("Leche evaporada 950 a partir de 5 a 850").single().precio!!.valor)
        assertEquals("pasta dental", ofertas("Pasta de dientes de 100g con mentol 850").single().productoBase)
        assertEquals("crema de piel", ofertas("Crema d piel de leche -- 2500").single().productoBase)
        assertTrue(ofertas("Gorra champ 2022 gris 2000").none { it.productoBase == "champu" })
    }

    @Test fun `la oferta guarda el tipo o la marca que dice el anuncio`() {
        val o = ofertas("""
            arros guyanes 480 la lb domicilio a partir de 5lb
            queso gouda aleman vima 27500
            detergente mina 500g a 1300
            jabon de carbon 100g a 800
            salchicha 10 unidades a 1200
            azucar blanca 570 la lb
            pollo de 10 lb a 9400
            leche en polvo de la amarillita 3000
        """.trimIndent())
        fun d(base: String) = o.first { it.productoBase == base }.descripcion
        assertEquals("guyanes", d("arroz"))
        assertEquals("arroz", o.first { it.productoBase == "arroz" }.producto)
        assertEquals("gouda aleman vima", d("queso"))
        assertEquals("mina", d("detergente"))
        assertEquals("de carbon", d("jabon"))
        assertNull(d("salchichas"))
        assertNull(d("azucar"))
        assertNull(d("pollo"))
        assertNull(d("leche en polvo"))
    }
}
