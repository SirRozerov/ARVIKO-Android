package arviko.motor

import arviko.motor.extraccion.ExtractorOfertas
import arviko.motor.modelo.Moneda
import arviko.motor.modelo.Oferta
import arviko.motor.modelo.UnidadBase
import arviko.motor.reglas.Comparador
import arviko.motor.reglas.OfertaFechada
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Los dos defectos pendientes tras la revisión final (2 dic 2026):
 * 1. «Huevos x 30» tomaba el 30 como precio.
 * 2. Una variante que va DETRÁS de la cantidad («arroz 5 kg importado») se perdía.
 */
class CantidadXyVariantesTest {
    private val ex = ExtractorOfertas()
    private fun o(t: String): Oferta = assertNotNull(ex.extraerTexto(t), t)

    // --- Defecto 1: «x N» como número de unidades -------------------------------
    @Test fun `DEFECTO 1 - huevos x 30 son 30 unidades y no un precio`() {
        // Antes: precio 30, sin cantidad.
        val r = o("Huevos x 30")
        assertNull(r.precio)
        assertEquals(30.0, r.cantidad?.valorBase); assertEquals(UnidadBase.UNIDAD, r.cantidad?.unidadBase)
    }

    @Test fun `DEFECTO 1 - huevos x 30 con precio da cantidad y precio unitario`() {
        // Antes: precio correcto pero sin cantidad.
        for (t in listOf("Huevos x 30 a 2700", "Huevos x30 2700 cup", "Huevos x 30 en 2700 CUP, disponible")) {
            val r = o(t)
            assertEquals(2700.0, r.precio?.valor, t)
            assertEquals(30.0, r.cantidad?.valorBase, t)
            assertEquals(90.0, r.precioUnitario, t)
        }
    }

    @Test fun `x seguido de precio con moneda sigue siendo precio`() {
        val r = o("Pollo entero 5 lb x 2500 CUP")
        assertEquals(2500.0, r.precio?.valor); assertEquals(2.26796185, r.cantidad?.valorBase)
        assertEquals(2500.0, o("Pollo 5 lb x 2500").precio?.valor) // tras una cantidad, «x N» es precio
        assertEquals(30.0, o("Huevos x 30 cup").precio?.valor)    // con moneda pegada es precio
        assertNull(o("Huevos x 30 cup").cantidad)
    }

    @Test fun `x N en un producto que no se vende por unidades no se convierte en cantidad sin otro precio`() {
        // «Pollo x 500»: lo habitual es que 500 sea el precio. Se mantiene como precio con confianza baja.
        val r = o("Pollo x 500")
        assertEquals(500.0, r.precio?.valor); assertNull(r.cantidad)
        // Con otro precio en el texto, sí es una cantidad de unidades.
        val conPrecio = o("Pollo x 2 a 5000 cup")
        assertEquals(5000.0, conPrecio.precio?.valor); assertEquals(2.0, conPrecio.cantidad?.valorBase)
    }

    @Test fun `mas formatos de x N`() {
        assertEquals(30.0, o("Huevos x 30 unidades 2700 cup").cantidad?.valorBase)
        assertEquals(12.0, o("HUEVOS X12 a 1100").cantidad?.valorBase)
        assertEquals(1100.0, o("HUEVOS X12 a 1100").precio?.valor)
        assertNull(o("Huevos x 2.5k").cantidad)          // «2.5k» es precio
        assertEquals(2500.0, o("Huevos x 2.5k").precio?.valor)
        // Cuatro cifras ya no se leen como piezas: «x 1000» sigue siendo un precio (confianza baja).
        assertEquals(1000.0, o("Huevos x 1000").precio?.valor)
        assertNull(o("Huevos x 1000").cantidad)
    }

    @Test fun `formatos parecidos que ya funcionaban no cambian`() {
        assertEquals(30.0, o("Huevos cartón de 30 a 1800 cup").cantidad?.valorBase)
        assertEquals(60.0, o("Huevos cartón de 30 a 1800 cup").precioUnitario)
        assertEquals(2.0, o("Arroz 2 x 1 kg 500 cup").cantidad?.valorBase)
        assertEquals(30.0, o("Huevos 30 u 2700 cup").cantidad?.valorBase)
        assertEquals(1.0, o("Huevo 90 cup c/u").cantidad?.valorBase)
    }

    // --- Defecto 2: variante detrás de la cantidad -------------------------------
    @Test fun `DEFECTO 2 - arroz 5 kg importado conserva la variante`() {
        // Antes: «arroz».
        val r = o("Arroz 5 kg importado 3000 cup")
        assertEquals("arroz importado", r.producto)
        assertEquals(3000.0, r.precio?.valor); assertEquals(5.0, r.cantidad?.valorBase)
        assertEquals("arroz importado", o("Arroz importado 5 kg 3000 cup").producto) // el orden ya admitido no cambia
    }

    @Test fun `DEFECTO 2 - mismo problema con colores y con formas de varias palabras`() {
        // Antes: «frijoles», «leche», «arroz».
        assertEquals("frijoles negro", o("Frijoles 1 lb negros 250 cup").producto)
        assertEquals("frijoles colorado", o("Frijol 2 lb colorado 520 cup").producto)
        assertEquals("leche en polvo", o("Leche 1 kg en polvo 2400 cup").producto)
        assertEquals("arroz integral", o("Arroz 1/2 kg integral 200 cup").producto)
        assertEquals("arroz precocido", o("Arroz 2 x 1 kg precocido 1000 cup").producto)
    }

    @Test fun `mas formatos de variante tras la cantidad`() {
        assertEquals("arroz importado", o("Arroz 5kg importado 3000 cup").producto)
        assertEquals("arroz importado", o("ARROZ 5 KG IMPORTADO 3000 CUP").producto)
        assertEquals("frijoles negro", o("frijoles 1 libra negras 260 cup").producto)
        assertEquals("azucar prieta", o("Azucar 1 kg prieta 300 cup").producto)
        assertEquals(5.0, o("Arroz 5 kg importado 3000 cup").cantidad?.valorBase)
    }

    @Test fun `la variante tras la cantidad separa la comparacion del producto generico`() {
        val ofertas = listOf("Frijoles 1 lb negros 250 cup", "Frijoles 1 lb 200 cup")
            .mapIndexed { i, t -> OfertaFechada(o(t), "g", "r$i", null) }
        val c = Comparador.comparar(ofertas)
        // Comparador agrupa por moneda y magnitud; el producto distinto se comprueba aquí.
        assertEquals(setOf("frijoles negro", "frijoles"), ofertas.map { it.oferta.producto }.toSet())
        assertEquals(Moneda.CUP, c.grupos.single().moneda)
    }

    @Test fun `una palabra que no es variante no se pega al producto`() {
        assertEquals("arroz", o("Arroz 5 kg 3000 cup").producto)
        assertEquals("arroz", o("Arroz 5 kg bueno 3000 cup").producto)
        assertEquals("frijoles", o("Frijoles 1 lb 250 cup negociable").producto)
        // La variante solo se busca justo después de la cantidad, no en cualquier parte.
        assertEquals("arroz", o("Arroz 5 kg 3000 cup, el importado se acabó").producto)
    }

    @Test fun `la variante tras la cantidad no roba el producto siguiente`() {
        val os = ex.extraer(arviko.motor.modelo.Publicacion("p", "g", null, "Arroz 5 kg 3000 cup\nFrijoles 1 lb negros 250 cup")).ofertas
        assertEquals(listOf("arroz", "frijoles negro"), os.map { it.producto })
        assertTrue(os.all { it.precio != null })
    }
}
