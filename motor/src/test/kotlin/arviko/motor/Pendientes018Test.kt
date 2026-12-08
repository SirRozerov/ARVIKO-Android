package arviko.motor

import arviko.motor.extraccion.ExtractorOfertas
import arviko.motor.modelo.Publicacion
import arviko.motor.normalizacion.Texto
import arviko.motor.reglas.DetectorDetalles
import arviko.motor.reglas.TipoDetalle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Fallos vistos al probar la 0.18.0 en un teléfono (5 dic 2026): contramuslos llamados «muslo de
 * pollo», la presentación (paquete, jaba…) que no se veía y un catálogo sin precios que se guardaba
 * como una sola oferta («televisor … play station 2»). Los textos imitan los anuncios.
 */
class Pendientes018Test {
    private val ex = ExtractorOfertas()
    private fun ofertas(t: String) = ex.extraer(Publicacion("p", "g", CorpusFicticio.HOY, t)).ofertas

    private val polloServy = """
        -paquete de pollo sellado que trae entre 9 y 10 muslos en 4500
        -paquete sellado de contramuslos de 4 lb en 4300
        -paquete de pollo sellado de 10 lb de muslos en 9500
        -picadillo de pollo en 800 la libra con domicilio por 5 libras
        -pomo de aceite de 900 ml del oscuro en 2850
        -domicilios gratis y rapido con calidad garantizada
    """.trimIndent()

    @Test fun `el contramuslo es su propio producto`() {
        val o = ofertas(polloServy)
        assertEquals(listOf("muslo de pollo", "contramuslo de pollo", "muslo de pollo", "picadillo", "aceite"), o.map { it.productoBase })
        assertEquals(4300.0, o[1].precio!!.valor)
    }

    @Test fun `muslos y contramuslos juntos son su propio producto (0 20)`() {
        val o = ofertas("Jabas de pollo de 5lbs de muslos y contramuslos grandes en \$4700.").single()
        assertEquals("muslo y contramuslo de pollo", o.productoBase)
    }

    @Test fun `contramuslos sueltos`() {
        assertEquals("contramuslo de pollo", ofertas("Contramuslos de pollo 4 lb 4100").single().productoBase)
        assertEquals("contramuslo de pollo", ofertas("pollo de contramuslo 10 lb en 9000").single().productoBase)
    }

    @Test fun `la presentacion de cada oferta`() {
        val texto = Texto.normalizar(polloServy)
        val o = ofertas(polloServy)
        val det = DetectorDetalles.porOferta(texto, o.map { it.textoSegmento })
        fun pres(i: Int) = det[i].firstOrNull { it.tipo == TipoDetalle.PRESENTACION }?.texto
        assertEquals("Paquete sellado", pres(0))
        assertEquals("Paquete sellado", pres(1))
        assertEquals("Por peso", pres(3))
        assertEquals("Pomo", pres(4))
        // El domicilio del pie sigue valiendo para todas.
        assertTrue(det.all { d -> d.any { it.tipo == TipoDetalle.DOMICILIO } })
    }

    @Test fun `presentacion solo si la oferta la dice`() {
        assertEquals("Jaba", DetectorDetalles.presentacion("jaba de pollo de 5 lb en 4700")?.texto)
        assertEquals("Caja", DetectorDetalles.presentacion("malta guajira caja 6000")?.texto)
        assertNull(DetectorDetalles.presentacion("telefono samsung nuevo en su caja 180 usd"))
        assertNull(DetectorDetalles.presentacion("arroz 5 lb 1500"))
    }

    private val catalogo = """
        se vende
        nevera
        espejo
        juego de muebles acolchonado en rojo
        ventilador
        lavadora
        planta electrica
        bicicleta electrica
        puerta de madera
        televisor de 32 pulgadas
        cover para los telefonos
        play station 2 piratiado
        telefonos nuevos en sus cajas
    """.trimIndent()

    @Test fun `un catalogo sin precios se parte en un articulo por linea`() {
        val o = ofertas(catalogo)
        assertTrue(o.size >= 12, "salieron ${o.size}: ${o.map { it.producto }}")
        val tele = o.single { it.textoSegmento.contains("televisor") }
        assertTrue("play" !in tele.textoSegmento, tele.textoSegmento)
        assertTrue(o.any { it.textoSegmento == "play station 2 piratiado" })
        assertTrue(o.any { it.textoSegmento == "cover para los telefonos" })
        assertTrue(o.none { it.textoSegmento.startsWith("se vende") && it.textoSegmento.length < 10 })
    }

    @Test fun `una ficha de un solo producto no se parte`() {
        val o = ofertas("""
            Televisor Samsung 43 pulgadas
            nuevo en su caja
            con su control
            garantia de 3 meses
            precio 350 usd
        """.trimIndent())
        assertEquals(1, o.size, o.map { it.textoSegmento }.toString())
        assertEquals(350.0, o.single().precio!!.valor)
    }

    @Test fun `dos productos con precio en una linea separada por coma`() {
        val o = ofertas("Arroz 1 lb 280, frijoles negros 1 lb 300")
        assertEquals(listOf("arroz" to 280.0, "frijoles negro" to 300.0), o.map { it.producto to it.precio!!.valor })
    }

    @Test fun `un numero pequeno delante sigue contando piezas`() {
        val o = ofertas("Paquete de pollo que trae 10 muslos 4500").single()
        assertEquals(4500.0, o.precio!!.valor)
    }

    @Test fun `moto g es un telefono y motos de gasolina una moto`() {
        assertEquals("telefono", ofertas("Moto g play 2023 nuevo 120 usd").single().productoBase)
        assertEquals("moto", ofertas("Motos de gasolina 125cc 1800 usd").single().productoBase)
    }

    @Test fun `motor no es moto y recarga movil no es un telefono`() {
        assertTrue(ofertas("Motor de lavadora daewoo a 10 mil").none { it.productoBase == "moto" })
        assertEquals("recarga movil", ofertas("Recarga movil 120 por 350 cup").first().productoBase)
    }
}
