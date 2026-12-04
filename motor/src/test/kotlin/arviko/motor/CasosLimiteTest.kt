package arviko.motor

import arviko.motor.extraccion.ExtractorOfertas
import arviko.motor.modelo.Disponibilidad
import arviko.motor.modelo.Moneda
import arviko.motor.modelo.Oferta
import arviko.motor.modelo.Publicacion
import arviko.motor.modelo.UnidadBase
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Casos límite añadidos en la auditoría de calidad (2 dic 2026). Cada uno salió de una
 * sonda con ~70 textos sobre el motor; los que fallaban antes de las correcciones están
 * marcados con «DEFECTO» y el valor que devolvía.
 */
class CasosLimiteTest {
    private val ex = ExtractorOfertas()
    private fun todas(t: String) = ex.extraer(Publicacion("c", "g", null, t)).ofertas
    private fun o(t: String): Oferta = assertNotNull(ex.extraerTexto(t), t)

    // --- Precisión decimal -----------------------------------------------------
    @Test fun `DEFECTO - formato mixto 1 punto 425 coma 50 conserva los decimales`() {
        // Antes: 1425.0 (se perdían los ,50) y confianza MEDIA.
        val r = o("Aceite 1,5 L a 1.425,50 cup")
        assertEquals(1425.5, r.precio?.valor)
        assertEquals(Moneda.CUP, r.moneda)
        assertEquals(950.3333, r.precioUnitario)
        assertEquals(1425.5, o("Aceite 1.5 L 1,425.50 cup").precio?.valor)
    }

    @Test fun `DEFECTO - el precio unitario se redondea a 4 decimales de forma estable`() {
        // Antes: 1102.3113109243877 y 2.2679618500000003 kg (ruido binario).
        val r = o("Pollo 5 lb 2500 cup")
        assertEquals(2.26796185, r.cantidad?.valorBase)
        assertEquals(1102.3113, r.precioUnitario)
        assertEquals(300.0, o("Arroz 0,3 kg 90 cup").precioUnitario) // 90/0.3 = 300.00000000000006 sin redondeo
    }

    @Test fun `coma decimal en cantidades y miles en precios`() {
        assertEquals(0.5, o("Arroz 0,5 kg 150 cup").cantidad?.valorBase)
        assertEquals(3000.0, o("Arroz 5 kg 3.000 cup").precio?.valor)
        assertEquals(3000.0, o("Arroz 5 kg 3,000 cup").precio?.valor)
    }

    @Test fun `DEFECTO - separador de tres cifras en kg o litros es decimal y se avisa`() {
        // Antes: «1,500 kg» = 1500 kg. Una compra minorista de 1,5 t es inverosímil.
        val r = o("Queso 1,500 kg 3000 cup")
        assertEquals(1.5, r.cantidad?.valorBase)
        assertTrue(r.avisos.any { "separador" in it })
        // En gramos se mantiene la lectura de miles: 1.500 g = 1,5 kg.
        assertEquals(1.5, o("Queso 1.500 g 3000 cup").cantidad?.valorBase)
    }

    // --- Cantidades y unidades -------------------------------------------------
    @Test fun `DEFECTO - fracciones y medio kilo`() {
        // Antes: «1/2 kg» = 2 kg.
        assertEquals(0.5, o("Arroz 1/2 kg 150 cup").cantidad?.valorBase)
        assertEquals(0.25, o("Cafe 1/4 kg 600 cup").cantidad?.valorBase)
        assertEquals(0.5, o("Arroz medio kilo 150 cup").cantidad?.valorBase)
        assertEquals(0.226796185, o("Queso media libra 500 cup").cantidad?.valorBase)
    }

    @Test fun `DEFECTO - paquetes N x M`() {
        // Antes: 1 kg.
        assertEquals(2.0, o("Arroz 2 x 1 kg 500 cup").cantidad?.valorBase)
        assertEquals(250.0, o("Arroz 2 x 1 kg 500 cup").precioUnitario)
    }

    @Test fun `DEFECTO - envases contables como latas y botellas`() {
        // Antes: sin cantidad.
        val r = o("Cerveza 24 latas 7200 cup")
        assertEquals(24.0, r.cantidad?.valorBase); assertEquals(UnidadBase.UNIDAD, r.cantidad?.unidadBase)
        assertEquals(300.0, r.precioUnitario)
    }

    @Test fun `DEFECTO - precio por unidad expresado como la libra, el kilo, por libra, cup lb y c u`() {
        // Antes: sin cantidad ni precio unitario en todos.
        for ((t, esperado) in listOf(
            "Pollo a 500 la libra" to 1102.3113, "Pollo 500 cup la libra" to 1102.3113, "Pollo 500 cup/lb" to 1102.3113,
            "Arroz 120 cup por libra" to 264.5547, "Arroz 250 cup el kilo" to 250.0, "Aceite 900 cup el litro" to 900.0,
        )) assertEquals(esperado, o(t).precioUnitario, t)
        val cu = o("Huevo 90 cup c/u")
        assertEquals(1.0, cu.cantidad?.valorBase); assertEquals(UnidadBase.UNIDAD, cu.cantidad?.unidadBase)
    }

    @Test fun `una unidad suelta sin numero no es cantidad`() {
        assertNull(o("Arroz bueno, el kilo esta caro").cantidad)
        assertNull(o("Pollo, pregunten por libras").precio)
    }

    // --- Monedas ----------------------------------------------------------------
    @Test fun `DEFECTO - una moneda ya usada no se reasigna al numero siguiente`() {
        // Antes: «3000 cup (2 disponibles)» generaba el aviso de varios precios porque «cup 2» contaba como precio.
        val r = o("Arroz 5 kg 3000 cup (2 disponibles)")
        assertEquals(3000.0, r.precio?.valor)
        assertTrue(r.avisos.none { "varios precios" in it }, r.avisos.toString())
    }

    @Test fun `monedas en palabras, con acento y simbolos`() {
        assertEquals(Moneda.USD, o("Arroz 10 dólares").moneda)
        assertEquals(Moneda.MLC, o("Arroz 10 mlc").moneda)
        assertEquals(Moneda.EUR, o("Arroz 10 euros").moneda)
        assertEquals(Moneda.CUP, o("Arroz 25 pesos la libra").moneda)
        assertNull(o("Arroz 3000\$").moneda)
    }

    @Test fun `dos precios en monedas distintas se avisa y se toma el primero`() {
        val r = o("Arroz 10 USD o 3000 CUP")
        assertEquals(10.0, r.precio?.valor); assertEquals(Moneda.USD, r.moneda)
        assertTrue(r.avisos.any { "varios precios" in it })
    }

    @Test fun `DEFECTO - x seguido de cantidad no gana al precio introducido por a`() {
        // Antes: «Huevos x 30 a 2700» -> precio 30.
        assertEquals(2700.0, o("Huevos x 30 a 2700").precio?.valor)
    }

    // --- Disponibilidad -----------------------------------------------------------
    @Test fun `DEFECTO - no hay problema o rebaja no significa agotado`() {
        // Antes: NO_DISPONIBLE.
        assertEquals(Disponibilidad.NO_DECLARADA, o("Arroz 5 kg 3000 cup, no hay problema con la entrega").disponibilidad)
        assertEquals(Disponibilidad.NO_DECLARADA, o("Se vende pollo 2500 cup no hay rebaja").disponibilidad)
        assertEquals(Disponibilidad.NO_DECLARADA, o("Pollo 2500 cup, no tengo cambio").disponibilidad)
        assertEquals(Disponibilidad.NO_DISPONIBLE, o("Pollo 2500 cup, no hay").disponibilidad)
        assertEquals(Disponibilidad.NO_DISPONIBLE, o("No hay pollo").disponibilidad)
    }

    @Test fun `DEFECTO - vendido el de 5 kg es agotamiento parcial y la cantidad es la que queda`() {
        // Antes: cantidad 5 kg y NO_DISPONIBLE.
        val r = o("Arroz: vendido el de 5 kg, queda el de 1 kg a 700 cup")
        assertEquals(1.0, r.cantidad?.valorBase)
        assertEquals(700.0, r.precioUnitario)
        assertEquals(Disponibilidad.DISPONIBLE, r.disponibilidad)
    }

    @Test fun `reservas negadas no son reservado`() {
        assertEquals(Disponibilidad.NO_DECLARADA, o("Arroz 5 kg 3000 cup. Sin reservas, el primero que llegue").disponibilidad)
        assertEquals(Disponibilidad.NO_DECLARADA, o("No reservo. Arroz 5 kg 3000 cup").disponibilidad)
    }

    // --- Separación de productos -------------------------------------------------
    @Test fun `DEFECTO - la cabecera solo aplica su disponibilidad y no hereda el agotado de otra linea`() {
        // Antes: el arroz salía NO_DISPONIBLE porque otra línea decía «agotado».
        val os = todas("Todo disponible:\nArroz 5 kg 3000 cup\nAceite 1 L 950 cup agotado")
        assertEquals(listOf(Disponibilidad.DISPONIBLE, Disponibilidad.NO_DISPONIBLE), os.map { it.disponibilidad })
    }

    @Test fun `DEFECTO - frases separadas por punto con productos distintos`() {
        // Antes: una sola oferta de arroz NO_DISPONIBLE.
        val os = todas("Hay arroz. No hay frijoles.")
        assertEquals(listOf("arroz" to Disponibilidad.DISPONIBLE, "frijoles" to Disponibilidad.NO_DISPONIBLE),
            os.map { it.producto to it.disponibilidad })
    }

    @Test fun `DEFECTO - disponibilidades distintas en la misma linea separan los productos`() {
        // Antes: una sola oferta de arroz NO_DISPONIBLE.
        val os = todas("Arroz disponible, frijoles agotados")
        assertEquals(listOf("arroz" to Disponibilidad.DISPONIBLE, "frijoles" to Disponibilidad.NO_DISPONIBLE),
            os.map { it.producto to it.disponibilidad })
    }

    @Test fun `DEFECTO - un solo precio para varios productos es un combo y no el precio del primero`() {
        // Antes: «arroz 3000 CUP», que contaminaba la comparación del arroz.
        val r = todas("Arroz, frijoles y azúcar: 3000 cup el combo").single()
        assertEquals("combo", r.categoria)
        assertTrue(r.producto.startsWith("combo"), r.producto)
        assertTrue(r.avisos.any { "combo" in it })
    }

    @Test fun `varios productos sin precio no inventan combo ni ofertas`() {
        val r = todas("Hay pollo y arroz, pregunten").single()
        assertEquals("pollo", r.producto)
        assertNull(r.precio)
    }

    @Test fun `variantes y accesorios no generan ofertas extra`() {
        assertEquals(1, todas("Vendo celular Samsung A15 128 GB en 180 USD, con cargador").size)
        assertEquals(1, todas("Frijoles negros 1 lb 250 cup").size)
    }

    // --- Normalización -------------------------------------------------------------
    @Test fun `DEFECTO - letras y digitos decorativos de Telegram se normalizan`() {
        // Antes: «𝐀𝐫𝐫𝐨𝐳 𝟓 𝐤𝐠 𝟑𝟎𝟎𝟎 𝐜𝐮𝐩» quedaba vacío (ni producto ni números).
        val r = o("𝐀𝐫𝐫𝐨𝐳 𝟓 𝐤𝐠 𝟑𝟎𝟎𝟎 𝐜𝐮𝐩")
        assertEquals("arroz", r.producto); assertEquals(3000.0, r.precio?.valor); assertEquals(5.0, r.cantidad?.valorBase)
        assertEquals(3000.0, o("Arroz ５ kg ３０００ cup").precio?.valor) // dígitos de ancho completo
    }

    @Test fun `espacio duro y mayusculas`() {
        assertEquals(5.0, o("ARROZ 5 KG 3000 CUP").cantidad?.valorBase)
        assertEquals(Moneda.CUP, o("ARROZ 5 KG 3000 CUP").moneda)
    }

    @Test fun `DEFECTO - nombre provisional sin unidades ni especificaciones`() {
        // Antes: «kg», «laptop gb ram», «tv pulgadas».
        // Desde la ampliación del léxico (2 dic 2026) «laptop» es un producto reconocido.
        assertEquals("laptop", o("Laptop 16 GB RAM 512 GB SSD 450 usd").producto)
        assertEquals("tablero ram ssd", o("Tablero 16 GB RAM 512 GB SSD 450 usd").producto)
        assertEquals("televisor", o("TV 32 pulgadas 250 usd").producto) // «tv» entró en el léxico el 2 dic 2026
        assertEquals("", o("1 kg").producto)
    }

    @Test fun `especificaciones y direcciones no son precio ni cantidad`() {
        for (t in listOf("Laptop 16 GB RAM 512 GB SSD 450 usd", "TV 32 pulgadas 250 usd", "Bateria 5000 mAh 30 usd")) {
            val r = o(t); assertNull(r.cantidad, t); assertEquals(Moneda.USD, r.moneda, t)
        }
        assertEquals(3000.0, o("Calle 5 #123 entre 2 y 4. Arroz 5 kg 3000 cup").precio?.valor)
        assertEquals(3000.0, o("Llamar después de las 5 pm. Arroz 5 kg 3000 cup").precio?.valor)
    }
}
