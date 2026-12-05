package arviko.motor

import arviko.motor.busqueda.InterpreteConsulta
import arviko.motor.busqueda.MotorBusqueda
import arviko.motor.extraccion.ExtractorOfertas
import arviko.motor.modelo.Moneda
import arviko.motor.modelo.Publicacion
import arviko.motor.modelo.TipoAnuncio
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Correcciones aprobadas tras la primera prueba real (La Tiendita de Colón, 2 dic 2026).
 * Los textos imitan los patrones encontrados, sin copiar mensajes reales ni datos personales.
 */
class PruebaRealCorreccionesTest {
    private val ex = ExtractorOfertas()
    private fun todas(t: String) = ex.extraer(Publicacion("p", "g", CorpusFicticio.HOY, t)).ofertas

    // --- 1. Repetidos -------------------------------------------------------------
    @Test fun `el mismo anuncio publicado muchas veces se muestra una vez, el mas reciente`() {
        val motor = MotorBusqueda(interprete = InterpreteConsulta(hoy = { CorpusFicticio.HOY }))
        for (d in 0L..9L) motor.indexar(Publicacion("R$d", "g", CorpusFicticio.HOY.minusDays(d), "Aceite 1 L 950 cup, disponible"))
        motor.indexar(Publicacion("X", "g", CorpusFicticio.HOY, "Aceite 1 L 990 cup"))
        val r = motor.buscar("aceite")
        assertEquals(listOf("R0", "X"), r.ofertas.map { it.referencia })
    }

    // --- 2. Divisas -----------------------------------------------------------------
    @Test fun `compro usd a 930 es una oferta de compra de dolares a 930 CUP`() {
        val o = todas("Compro USD a 930\nCompro USD a 930\nPago en billetes grandes").single()
        assertEquals("dolar (usd)", o.producto); assertEquals("divisas", o.categoria)
        assertEquals(930.0, o.precio?.valor); assertEquals(Moneda.CUP, o.moneda)
        assertEquals(TipoAnuncio.COMPRA, o.tipo)
        assertEquals(930.0, o.precioUnitario)
    }

    @Test fun `vendo usd y varias divisas en un mismo anuncio`() {
        val v = todas("Vendo 1000 usd a 990\ndomicilio al momento").single()
        assertEquals(TipoAnuncio.VENTA, v.tipo); assertEquals(990.0, v.precio?.valor)
        val dos = todas("Compro usd 965\nCompro euros 1020")
        assertEquals(listOf("dolar (usd)" to 965.0, "euro" to 1020.0), dos.map { it.producto to it.precio?.valor })
    }

    @Test fun `usd como moneda del precio de otro producto no es una divisa`() {
        val o = todas("Vendo celular Samsung A15 en 180 USD").single()
        assertEquals("telefono samsung a15", o.producto); assertEquals(Moneda.USD, o.moneda)
        assertEquals(TipoAnuncio.VENTA, o.tipo)
    }

    @Test fun `por defecto la busqueda muestra ventas y con quien compra tambien las compras`() {
        val i = InterpreteConsulta(hoy = { CorpusFicticio.HOY })
        val motor = MotorBusqueda(interprete = i)
        motor.indexar(Publicacion("C", "g", CorpusFicticio.HOY, "Compro USD a 930"))
        motor.indexar(Publicacion("V", "g", CorpusFicticio.HOY, "Vendo USD a 990"))
        assertEquals(listOf("V"), motor.buscar("dolares").ofertas.map { it.referencia })
        assertEquals(setOf("C", "V"), motor.buscar("dolares quien compra").ofertas.map { it.referencia }.toSet())
    }

    @Test fun `compro un producto tambien es demanda`() {
        assertEquals(TipoAnuncio.COMPRA, todas("Compro nevera rota, pago bien").single().tipo)
        assertEquals(TipoAnuncio.VENTA, todas("Vendo nevera 45000 cup").single().tipo)
    }

    // --- 3. Líneas con precio y producto desconocido ----------------------------------
    @Test fun `una linea con precio y producto desconocido es su propia oferta y no cambia la anterior`() {
        val os = todas("Paquete de salchicha de 10 unidades en 1300\nTubo de jamon del bueno de 500g en 1800\nCajas de turron en 10000")
        assertEquals(1300.0, os.first { it.producto == "salchichas" }.precio?.valor)
        assertEquals(1800.0, os.first { it.producto == "jamon" }.precio?.valor)
        val desconocidas = os.filter { !it.productoReconocido }
        assertEquals(listOf(10000.0), desconocidas.map { it.precio?.valor })
        assertTrue(os.none { it.avisos.any { a -> "varios precios" in a } })
    }

    @Test fun `una linea sin nombre propio sigue uniendose a la anterior`() {
        val os = todas("Pollo entero disponible\n5 lb x 2500 CUP")
        assertEquals(1, os.size); assertEquals(2500.0, os.single().precio?.valor)
        assertEquals(1, todas("Arroz 5 kg 3000 cup\ndomicilio gratis por 50").size)
    }

    @Test fun `lista de farmacia sin productos del lexico da una oferta por linea`() {
        val os = todas("Medicamentos a buen precio\nAmoxicilina 500 mg 600\nCaptopril 25 mg 400\nDiazepam 10mg 900")
        assertEquals(listOf(600.0, 400.0, 900.0), os.map { it.precio?.valor })
        assertTrue(os.all { it.esMedicamento })
        assertEquals(listOf(false, false, true), os.map { it.medicamentoControlado })
    }

    // --- 4. «sin X» y «X de Y» no son combos --------------------------------------------
    @Test fun `champu sin sal es un producto`() {
        val o = todas("Juego de shampoo sin sal y mascarilla 5500").single()
        assertEquals("champu sin sal", o.producto); assertEquals("champu", o.productoBase); assertEquals("sin sal", o.variante)
        assertFalse(o.esCombo)
        assertEquals("leche sin lactosa", todas("Leche sin lactosa 1 L 600 cup").single().producto)
    }

    @Test fun `sal negada en una descripcion no es un producto`() {
        val o = todas("Shampoo 500ml 3500 fresa coco sin sal sabila").single()
        assertEquals("champu", o.productoBase); assertFalse(o.esCombo)
    }

    @Test fun `x de pollo describe al primer producto`() {
        assertEquals("salchichas", todas("Paquete de salchicha de pollo de 10 unidades en 1200").single().producto)
        // Desde la 0.7, «pollo de muslos» es la parte (muslo de pollo), igual que «pollo… muslos» desde la 0.4.
        assertEquals("muslo de pollo", todas("Paquete de pollo de muslos de 4 lb en 4200").single().producto)
        val combo = todas("Arroz, frijoles y azúcar: 3000 cup el combo").single()
        assertTrue(combo.esCombo, "una enumeración real sigue siendo combo")
    }

    // --- 5. Teléfono como contacto -------------------------------------------------------
    @Test fun `telefono contacto no es un producto`() {
        val os = todas("Ofertas exclusivas\nTeléfono contacto\nLavadora semiautomática 45000 cup")
        assertEquals(listOf("lavadora"), os.map { it.producto })
        assertTrue(todas("Pintura 1 galon 3000 cup, llamar al teléfono 53123456").none { it.producto == "telefono" })
        assertTrue(todas("Teléfono 53123456\nArroz 5 kg 3000 cup").none { it.producto == "telefono" })
    }

    @Test fun `un telefono en venta sigue siendo un producto`() {
        assertEquals("telefono", todas("Vendo teléfono Samsung 120 usd").single().producto)
        assertEquals("telefono", todas("Vendo celular").single().producto)
    }

    @Test fun `los numeros de telefono nunca son precio`() {
        assertNull(todas("Teléfono contacto 53123456").firstOrNull()?.precio)
    }

    // --- Búsquedas reales (2 dic 2026) ----------------------------------------------
    @Test fun `numeros pequenos sin moneda no son precio`() {
        val pollo = todas("Jabas de pollo traen 4 muslos 2100")
        assertTrue(pollo.none { it.precio?.valor == 4.0 }, pollo.toString())
        // Antes salía 1 CUP («por 1»). 1200 o 1300 son lecturas posibles; 1 no.
        assertTrue(todas("Tubos de mortadella 1200 domicilio a partir de 2 por 1 1300").first().precio?.valor in setOf(1200.0, 1300.0))
        assertTrue(todas("Tintes de pelo 7.3 rubio 8.3 oro").none { it.precio != null })
        assertEquals(9.0, todas("Cargador 9 usd").single().precio?.valor, "con moneda sí vale")
    }

    @Test fun `huecos no se corrige a huevos`() {
        assertTrue(todas("Reductores 4 huecos eje cuadrado 300").none { it.producto == "huevos" })
    }

    @Test fun `dolares busca solo dolares`() {
        val i = InterpreteConsulta(hoy = { CorpusFicticio.HOY })
        val motor = MotorBusqueda(interprete = i)
        motor.indexar(Publicacion("U", "g", CorpusFicticio.HOY, "Vendo USD a 990"))
        motor.indexar(Publicacion("M", "g", CorpusFicticio.HOY, "Vendo MLC a 500"))
        assertEquals(listOf("U"), motor.buscar("dolares").ofertas.map { it.referencia })
        assertEquals(setOf("U", "M"), motor.buscar("divisas").ofertas.map { it.referencia }.toSet())
    }

    @Test fun `el mismo anuncio con el texto retocado se muestra una vez`() {
        val motor = MotorBusqueda(interprete = InterpreteConsulta(hoy = { CorpusFicticio.HOY }))
        motor.indexar(Publicacion("A", "g", CorpusFicticio.HOY.minusDays(1), "Arroz 1 lb 370\nFrijoles 1 lb 500"))
        motor.indexar(Publicacion("B", "g", CorpusFicticio.HOY, "Arroz 1 lb 370\nFrijoles 1 lb 520"))
        assertEquals(listOf("B"), motor.buscar("arroz").ofertas.map { it.referencia })
    }

    @Test fun `un numero que cuenta piezas de otro producto no parte la linea ni es precio`() {
        val os = todas("Paquete de pollo sellado que trae entre 9 y 10 muslos en 4500")
        assertEquals(listOf(4500.0), os.map { it.precio?.valor })
        assertEquals(listOf(4200.0), todas("Jabas de pollo traen 10 muslos 4200").map { it.precio?.valor })
        // Una enumeración real con precios propios se sigue partiendo.
        assertEquals(listOf(120.0, 300.0), todas("Arroz 1 lb a 120 cup y frijoles 1 lb a 300 cup").map { it.precio?.valor })
    }
}
