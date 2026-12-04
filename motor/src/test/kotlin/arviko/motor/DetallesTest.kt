package arviko.motor

import arviko.motor.normalizacion.Texto
import arviko.motor.reglas.DetectorDetalles
import kotlin.test.Test
import kotlin.test.assertEquals

/** Detalles del anuncio (0.5). Textos que imitan los patrones de los grupos, sin copiar mensajes. */
class DetallesTest {
    private fun d(t: String) = DetectorDetalles.analizar(Texto.normalizar(t)).map { it.texto }

    @Test fun `domicilio gratis, desde N y con zona`() {
        assertEquals(listOf("Domicilio gratis"), d("Aceite 900ml 2800\n🛵 DOMICILIO GRATIS 📦"))
        assertEquals(listOf("Hace domicilio"), d("Salchichas (1300) domicilio a partir de 2 por 1 (1400)"))
        // En la tarjeta, solo «Domicilio gratis»; el límite, en el detalle.
        val g = DetectorDetalles.analizar(Texto.normalizar("Arroz 5 lb 1500. Domicilio gratis a partir de 5 libras de arroz")).single()
        assertEquals("Domicilio gratis", g.texto)
        assertEquals("Domicilio gratis a partir de 5 libras de arroz", g.completo)
        assertEquals(g, DetectorDetalles.decodificar(DetectorDetalles.codificar(listOf(g))).single())
        val servy = DetectorDetalles.analizar(Texto.normalizar("domicilio incluido por mas de un producto de ser uno solo un costo de \$100 el fili de huevo")).single()
        assertEquals("Domicilio gratis", servy.texto)
        assertEquals("por mas de un producto", servy.condicion)
        assertEquals(null, DetectorDetalles.analizar(Texto.normalizar("Domicilio gratis desde el centro")).single().condicion)
        assertEquals(listOf("Domicilio gratis", "Entrega en Colon"), d("💰Domicilio gratis dentro de Colón y los más lejos por un costo adicional"))
        assertEquals(listOf("Domicilio con costo (500)"), d("Arroz 5kg 3000. De no quedarse con la mercancía 500 pesos el domicilio"))
        assertEquals(listOf("Hace domicilio"), d("Pollo 10 lb 9400, hacemos domicilio"))
        assertEquals(listOf("Sin domicilio"), d("Televisor 32 pulgadas, no hago domicilio"))
        assertEquals(emptyList(), d("Arroz 5 kg 3000 cup"))
    }

    @Test fun `forma de pago y billetes`() {
        assertEquals(listOf("Solo efectivo"), d("Huevos 3800. 💳No se acepta transferencia💳"))
        assertEquals(listOf("Efectivo", "Transferencia"), d("Pago en efectivo o transferencia"))
        assertEquals(listOf("Zelle"), d("Paquete de pollo 10 lb: 15 zelle"))
        assertEquals(listOf("No acepta billetes de 5 y 10"), d("🚨No se aceptan billetes de 5 pesos ni de 10"))
        assertEquals(listOf("No acepta todos los billetes"), d("No aceptamos menudo"))
    }

    @Test fun `nuevo, usado y garantia`() {
        assertEquals(listOf("Nuevo", "Garantía 3 meses"), d("Ventilador nuevo en su caja, garantía de 3 meses, 32000 cup"))
        assertEquals(listOf("Usado"), d("Bicicleta 26 usada en buen estado 25000"))
        assertEquals(listOf("Con garantía"), d("Celular A15 180 USD con garantía"))
        assertEquals(emptyList(), d("Mayonesa sellada de fábrica 500ml 1500"))
        assertEquals(emptyList(), d("OFERTAS EXCLUSIVAS: CALIDAD Y GARANTÍA"))
        // «nuevos productos» no habla del estado del artículo.
        assertEquals(emptyList(), d("Llegaron nuevos productos: arroz 3000"))
    }

    @Test fun `se guarda y se recupera igual`() {
        val ds = DetectorDetalles.analizar(Texto.normalizar("Domicilio gratis. No se acepta transferencia. Nuevo"))
        assertEquals(ds, DetectorDetalles.decodificar(DetectorDetalles.codificar(ds)))
    }
}

/** 0.17: condiciones de pago que no se avisaban. */
class CondicionesPago017Test {
    private fun d(t: String) = DetectorDetalles.analizar(Texto.normalizar(t)).map { it.texto }
    @Test fun `no transferencia ni billetes de 5 ni de 10, con falta`() {
        val r = d("arroz a 470 la lb\ntambien combos para las personas de q pagan desde alla\nno aceptamos tranferencia ni billetes de a 5 ni de 10\ndomicilio gratis")
        kotlin.test.assertTrue("Solo efectivo" in r, r.toString())
        kotlin.test.assertTrue("No acepta billetes de 5 y 10" in r, r.toString())
        kotlin.test.assertTrue("Pago desde el exterior" in r, r.toString())
        kotlin.test.assertTrue("Solo transferencia" in d("Aceite 950, solo por transferencia"))
    }
    @Test fun `domicilio de 5 en adelante es una condicion`() {
        val det = DetectorDetalles.analizar(Texto.normalizar("arroz a 470 la lb domicilio de 5 en adelante")).single()
        kotlin.test.assertEquals("Domicilio de 5 en adelante", det.completo)
    }
}
