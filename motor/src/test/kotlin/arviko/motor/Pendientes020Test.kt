package arviko.motor

import arviko.motor.extraccion.ExtractorOfertas
import arviko.motor.modelo.Moneda
import arviko.motor.modelo.Publicacion
import arviko.motor.modelo.UnidadBase
import arviko.motor.normalizacion.Texto
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * 0.20 (7 dic 2026): calidad de búsqueda con los fallos vistos en las ofertas reales del teléfono.
 * Unidades, varios productos en un anuncio y nombres. Los textos imitan los anuncios sin copiarlos.
 */
class Pendientes020Test {
    private val ex = ExtractorOfertas()
    private fun ofertas(t: String) = ex.extraer(Publicacion("p", "g", CorpusFicticio.HOY, t)).ofertas
    private fun una(t: String) = ofertas(t).single()

    // --- Unidades ---

    @Test fun `el pedido minimo no es la cantidad de la oferta`() {
        assertNull(una("Arroz a 470 domicilio a partir de 5lb").cantidad)
        assertNull(una("Frijoles negros 600 la libra, de 3 lb en adelante").cantidad?.takeIf { it.valorOriginal == 3.0 })
        assertEquals(1.0, una("Frijoles negros 600 la libra, de 3 lb en adelante").cantidad!!.valorOriginal)
        assertNull(una("Azucar 450 pedido minimo 10 lb").cantidad)
    }

    @Test fun `un fili de huevos son 30`() {
        val o = una("Fili de huevo en 3600 la mitad en 2000")
        assertEquals(3600.0, o.precio!!.valor)
        assertEquals(30.0, o.cantidad!!.valorBase)
        assertEquals(UnidadBase.UNIDAD, o.cantidad!!.unidadBase)
        assertEquals(120.0, o.precioUnitario)
        assertEquals(30.0, una("Carton de huevos 3900").cantidad!!.valorBase)
        assertEquals(15.0, una("Medio fili de huevos 2000").cantidad!!.valorBase)
    }

    @Test fun `piezas contadas delante del producto`() {
        assertEquals(4.0, una("Jabita de 4 muslos de pollo a 2100").cantidad!!.valorBase)
        assertEquals(4.0, una("Javas de pollo de 4 muslos grandes en 2200").cantidad!!.valorBase)
        // Libras siguen mandando sobre las piezas.
        assertEquals(UnidadBase.KILOGRAMO, una("Paquete de pollo de 10 lb de muslo en 5300").cantidad!!.unidadBase)
    }

    @Test fun `libra de al principio es una libra`() {
        val o = una("Libra de muslos de pollo grandes $1100")
        assertEquals(1.0, o.cantidad!!.valorOriginal)
        assertEquals(UnidadBase.KILOGRAMO, o.cantidad!!.unidadBase)
    }

    @Test fun `el precio por libra manda sobre el precio por saco`() {
        val o = una("Arroz guyanes importado cocina desgranado 450 la libra o 50 usd por sacos o 49500 pesos")
        assertEquals(450.0, o.precio!!.valor)
        assertEquals(1.0, o.cantidad!!.valorOriginal)
    }

    @Test fun `dos presentaciones con precio propio son dos ofertas`() {
        val l = ofertas("Tengo aceite de 900 ml por cajas a 2550 y porrones sellados de 17.25 litros a 45000 el porron")
        assertEquals(2, l.size)
        assertEquals(2550.0, l[0].precio!!.valor); assertEquals(0.9, l[0].cantidad!!.valorBase, 1e-9)
        assertEquals(45000.0, l[1].precio!!.valor); assertEquals(17.25, l[1].cantidad!!.valorBase, 1e-9)
        assertTrue(l.all { it.productoBase == "aceite" })
    }

    @Test fun `un telefono partido no es un precio`() {
        assertNull(una("Date el gusto y la comodidad que mereces 54 890616").precio)
        assertNull(una("Vasos de donuts tres leches, reserva el tuyo 5 3890616").precio)
    }

    // --- Varios productos en un anuncio ---

    @Test fun `en aceite describe la lata, no es otro producto`() {
        val o = una("Lata de sardina de 1kg en aceite en 4500")
        assertFalse(o.esCombo)
        assertEquals("sardinas", o.productoBase)
        assertEquals("atun", una("Lata de atun en aceite de 1kg en 7500").productoBase)
    }

    @Test fun `un accesorio para un producto no es ese producto`() {
        assertTrue(una("Base para neveras y refrigeradores ajustable 12500").productoBase != "refrigerador")
        assertTrue(una("Bases de tv fijas para la pared 5500").productoBase != "televisor")
        assertTrue(una("Soporte para sostener tu celular 800").productoBase != "telefono")
        assertTrue(una("Dispensador de aceite para cocina 1500").productoBase != "aceite")
        assertTrue(una("Hervidor de huevo 4000").productoBase != "huevos")
    }

    @Test fun `los enlaces no son productos`() {
        assertTrue(ofertas("https://play.google.com/store/apps/details?id=com.algo telefono").none { it.productoBase == "telefono" && it.textoSegmento.contains("google") })
        assertFalse(Texto.normalizar("mira https://t.me/canal/123 aqui").contains("t me"))
    }

    // --- Nombres ---

    @Test fun `muslo y contramuslo es su propio producto`() {
        assertEquals("muslo y contramuslo de pollo", una("Jabas de pollo de 5lbs de muslos y contramuslos grandes $4700").productoBase)
        assertEquals("muslo y contramuslo de pollo", una("Paquete de pollo de muslos y contramuslos 10lb $9000").productoBase)
        assertEquals("muslo de pollo", una("Jaba de 5 lb de muslos de pollo $ 4900").productoBase)
    }

    @Test fun `menos x 100 pesos no es el precio`() {
        assertEquals(560.0, una("Azucar blanca de la fina 560 la lb domicilio gratis a partir de 5lbs menos x 100 pesos billetes menores").precio!!.valor)
        assertEquals("muslo y contramuslo de pollo", una("Paquete de pollo de 10 libras de muslos contramuslos 9200").productoBase)
        assertFalse(Texto.normalizar("https //play google com/store/apps telefono").contains("google"))
    }

    @Test fun `palabra pegada a la cantidad`() {
        val o = una("Paquete de muslo con contramuslo d pollo10 lb 8900 mn")
        assertEquals(10.0, o.cantidad!!.valorOriginal)
        assertEquals(8900.0, o.precio!!.valor)
        assertEquals(Moneda.CUP, o.precio!!.moneda)
        assertEquals("aprox 2 muslos", Texto.normalizar("aprox 2muslos"))
        // Los modelos no se tocan.
        assertEquals("ps4 a15 128gb", Texto.normalizar("PS4 A15 128gb"))
    }

    @Test fun `recuperacion de fondos perdidos no son salchichas`() {
        assertTrue(ofertas("Recuperacion de fondos perdidos").none { it.productoBase == "salchichas" })
    }
}
