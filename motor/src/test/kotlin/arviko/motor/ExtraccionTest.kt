package arviko.motor

import arviko.motor.extraccion.ExtractorOfertas
import arviko.motor.modelo.Confianza
import arviko.motor.modelo.Disponibilidad
import arviko.motor.modelo.Moneda
import arviko.motor.modelo.UnidadBase
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ExtraccionTest {
    private val ex = ExtractorOfertas()
    private fun o(t: String) = assertNotNull(ex.extraerTexto(t), "sin oferta para: $t")

    @Test fun `precio cantidad y unidad basicos`() {
        val r = o("Vendo pollo entero 5 lb a 2500 cup")
        assertEquals("pollo", r.producto)
        assertEquals(2500.0, r.precio?.valor)
        assertEquals(Moneda.CUP, r.moneda)
        assertEquals(Confianza.ALTA, r.precio?.confianza)
        assertEquals(2.268, r.cantidad!!.valorBase, 0.001)
        assertEquals(UnidadBase.KILOGRAMO, assertNotNull(r.cantidad).unidadBase)
        assertEquals(1102.31, r.precioUnitario!!, 0.01)
    }

    @Test fun `regresion - emojis delante no convierten 5 kg en precio 5000`() {
        for (t in listOf("🔥🔥🔥 Arroz 5 kg", "🔥 Arroz 5 kg 3000", "🔥🔥🔥🔥 Arroz 5 kg 3000 cup")) {
            val r = o(t)
            assertEquals(5.0, r.cantidad?.valorBase, t)
            assertTrue(r.precio?.valor != 5000.0, "precio erróneo 5000 en: $t")
        }
        assertNull(o("🔥🔥🔥 Arroz 5 kg").precio)
        assertEquals(3000.0, o("🔥 Arroz 5 kg 3000").precio?.valor)
    }

    @Test fun `regresion - 5 kg nunca se lee como 5k`() {
        assertNull(o("Arroz 5 kg").precio)
        assertEquals(5.0, o("Arroz 5kg").cantidad?.valorBase)
    }

    @Test fun `regresion - precios entre 1900 y 2100 son precios`() {
        assertEquals(2000.0, o("Pollo 2000 cup").precio?.valor)
        assertEquals(2100.0, o("Pollo 2 kg 2100 cup").precio?.valor)
    }

    @Test fun `un anio con contexto no es precio`() {
        val r = o("Refrigerador modelo 2019 en 85000 cup")
        assertEquals(85000.0, r.precio?.valor)
    }

    @Test fun `regresion - el numero del envase no es precio`() {
        val r = o("Huevos cartón de 30")
        assertNull(r.precio)
        assertEquals(30.0, r.cantidad?.valorBase)
        val conPrecio = o("Huevos, cartón de 30 a 1800 cup, disponible.")
        assertEquals(1800.0, conPrecio.precio?.valor)
        assertEquals(60.0, conPrecio.precioUnitario!!, 0.001)
    }

    @Test fun `miles con k y con mil`() {
        assertEquals(2500.0, o("Pollo 5 lb 2.5k cup").precio?.valor)
        assertEquals(2500.0, o("Pollo 5 lb 2k5 cup").precio?.valor)
        assertEquals(1500.0, o("Aceite 1 l en 1.5 mil cup").precio?.valor)
        assertEquals(1500.0, o("pollo 1,5 kg a 1.500 cup").precio?.valor)
        assertEquals(1.5, o("pollo 1,5 kg a 1.500 cup").cantidad?.valorBase)
    }

    @Test fun `sin precio no se inventa`() {
        val r = o("Tengo pollo, pregunten")
        assertNull(r.precio)
        assertTrue("sin precio declarado" in r.avisos)
    }

    @Test fun `solo simbolo dolar es moneda ambigua`() {
        val r = o("Aceite 1 L \$950")
        assertEquals(950.0, r.precio?.valor)
        assertNull(r.moneda)
        assertTrue(r.avisos.any { it.startsWith("moneda ambigua") })
    }

    @Test fun `moneda no declarada se avisa`() {
        val r = o("Arroz 5 kg 3000")
        assertEquals(3000.0, r.precio?.valor)
        assertNull(r.moneda)
        assertTrue("moneda no declarada" in r.avisos)
    }

    @Test fun `telefonos no son precios`() {
        val r = o("Pechuga 2 kg x 3600 cup 📞 53123456")
        assertEquals(3600.0, r.precio?.valor)
        assertNull(o("Pollo, llamar al 5312 3456").precio)
    }

    @Test fun `especificaciones tecnicas no son precios`() {
        val r = o("Vendo celular Samsung A15 128 GB en 180 USD, con cargador.")
        assertEquals("telefono samsung a15", r.producto)
        assertEquals(180.0, r.precio?.valor)
        assertEquals(Moneda.USD, r.moneda)
        assertEquals(250.0, o("iPhone 11 64GB 250 usd").precio?.valor)
    }

    @Test fun `fechas y horas no son precios`() {
        assertEquals(950.0, o("Aceite 1 L 950 cup, entrega el 5/12 a las 10:30").precio?.valor)
        assertNull(o("Aceite disponible hasta el 15").precio)
    }

    @Test fun `porcentajes no son precios`() {
        assertEquals(800.0, o("Detergente 1 kg 800 cup, 20% de descuento").precio?.valor)
    }

    @Test fun `moneda delante del numero`() {
        assertEquals(Moneda.USD, o("Ventilador USD 45").moneda)
        assertEquals(45.0, o("Ventilador USD 45").precio?.valor)
    }

    @Test fun `quintal y gramos se convierten`() {
        assertEquals(45.359, o("Arroz 1 qq 50000 cup").cantidad!!.valorBase, 0.001)
        assertEquals(0.5, o("Cafe 500 g 1200 cup").cantidad!!.valorBase, 0.0001)
        assertEquals(2400.0, o("Cafe 500 g 1200 cup").precioUnitario!!, 0.01)
    }

    @Test fun `un mazo no tiene cantidad asumida`() {
        assertNull(o("Cebollino un mazo 100 cup").cantidad)
    }

    @Test fun `producto no reconocido se marca y conserva nombre provisional`() {
        // «bicicleta» entró en el léxico el 2 dic 2026; se usa otro artículo desconocido.
        val r = o("Vendo patineta electrica 900 usd")
        assertEquals(false, r.productoReconocido)
        assertEquals("patineta electrica", r.producto)
        assertEquals(900.0, r.precio?.valor)
    }

    @Test fun `disponibilidad - negativos positivos y no declarada`() {
        assertEquals(Disponibilidad.NO_DISPONIBLE, o("No hay pollo hoy, se acabo. Mañana llega.").disponibilidad)
        assertEquals(Disponibilidad.NO_DISPONIBLE, o("Aceite 1 L 950 cup no disponible").disponibilidad)
        assertEquals(Disponibilidad.NO_DISPONIBLE, o("Aceite 1 L 950 cup, ya no está disponible").disponibilidad)
        assertEquals(Disponibilidad.DISPONIBLE, o("Azucar 1 kg 320 cup. Disponible.").disponibilidad)
        assertEquals(Disponibilidad.NO_DECLARADA, o("detergen 1kg 850 CUP, oferta").disponibilidad)
        assertEquals(Disponibilidad.RESERVADO, o("Aceite 1 L 950 cup reservado").disponibilidad)
    }

    @Test fun `negacion sobre otra presentacion no agota la oferta`() {
        val r = o("Detergente en polvo 1 kg 900 cup. Disponible. No quedan de 500 g.")
        assertEquals(Disponibilidad.DISPONIBLE, r.disponibilidad)
        assertEquals(1.0, r.cantidad?.valorBase)
        assertEquals(900.0, r.precio?.valor)
        assertTrue(r.avisos.any { it.contains("presentación") })
    }

    @Test fun `publicacion vacia`() {
        val e = ex.extraer(arviko.motor.modelo.Publicacion("x", "g", null, "   "))
        assertTrue(e.ofertas.isEmpty())
        assertEquals(listOf("publicación vacía"), e.avisos)
    }

    @Test fun `todo el corpus ficticio produce exactamente una oferta por publicacion`() {
        for (p in CorpusFicticio.PUBLICACIONES) {
            val e = ex.extraer(p)
            assertEquals(1, e.ofertas.size, "publicación ${p.id}: ${e.ofertas.map { it.producto }}")
        }
    }
}
