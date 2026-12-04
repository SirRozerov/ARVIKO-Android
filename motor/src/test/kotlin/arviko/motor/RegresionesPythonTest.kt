package arviko.motor

import arviko.motor.busqueda.InterpreteConsulta
import arviko.motor.extraccion.ExtractorOfertas
import arviko.motor.modelo.Disponibilidad
import arviko.motor.modelo.Moneda
import arviko.motor.normalizacion.Canonizador
import arviko.motor.reglas.ClasificadorRespuesta
import arviko.motor.reglas.TipoRespuesta
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Los ocho fallos del parser Python confirmados en la auditoría
 * (docs/AUDITORIA-BUSCADOR-COLON.md, sección 3). Cada prueba usa la MISMA entrada
 * con la que se reprodujo el fallo en Python y comprueba el valor correcto.
 */
class RegresionesPythonTest {
    private val ex = ExtractorOfertas()
    private fun o(t: String) = assertNotNull(ex.extraerTexto(t), t)

    @Test fun `fallo 1 - emojis delante no convierten 5 kg en precio 5000`() {
        // Python: 5000.0 en los tres casos.
        val sinPrecio = o("🔥🔥🔥 Arroz 5 kg")
        assertNull(sinPrecio.precio)
        assertEquals(5.0, sinPrecio.cantidad?.valorBase)
        assertEquals(3000.0, o("🔥 Arroz 5 kg 3000").precio?.valor)
        assertEquals(3000.0, o("🔥🔥🔥🔥 Arroz 5 kg 3000").precio?.valor)
        assertEquals(600.0, o("🔥🔥🔥🔥 Arroz 5 kg 3000").precioUnitario)
    }

    @Test fun `fallo 2 - precios entre 1900 y 2100 se reconocen`() {
        // Python: None.
        val a = o("Pollo 2000 cup")
        assertEquals(2000.0, a.precio?.valor); assertEquals(Moneda.CUP, a.moneda)
        val b = o("Pollo 2 kg 2100 cup")
        assertEquals(2100.0, b.precio?.valor); assertEquals(1050.0, b.precioUnitario)
        // Un año con contexto sigue sin ser precio.
        assertEquals(85000.0, o("Refrigerador modelo 2019 en 85000 cup").precio?.valor)
    }

    @Test fun `fallo 3 - el numero del envase no es precio`() {
        // Python: precio 30.0.
        val r = o("Huevos cartón de 30")
        assertNull(r.precio)
        assertEquals(30.0, r.cantidad?.valorBase)
    }

    @Test fun `fallo 4 - no disponible es sin disponibilidad`() {
        // Python: confirmacion.
        assertEquals(TipoRespuesta.SIN_DISPONIBILIDAD, ClasificadorRespuesta.clasificar("no disponible").tipo)
        assertEquals(TipoRespuesta.SIN_DISPONIBILIDAD, ClasificadorRespuesta.clasificar("No está disponible").tipo)
        assertEquals(Disponibilidad.NO_DISPONIBLE, o("Aceite 1 L 950 cup no disponible").disponibilidad)
    }

    @Test fun `fallo 5 - esparrago no se convierte en pasta`() {
        // Python: pasta.
        assertNull(Canonizador().detectar("esparrago 200 cup"))
        assertEquals(false, o("esparrago 200 cup").productoReconocido)
    }

    @Test fun `fallo 6 - refrigerador se reconoce`() {
        // Python: «refrigerador cup».
        val r = o("refrigerador 80000 cup")
        assertEquals("refrigerador", r.producto)
        assertEquals(80000.0, r.precio?.valor)
    }

    @Test fun `fallo 7 - una negacion de otra presentacion no agota la oferta`() {
        // Python: no disponible.
        val r = o("Detergente en polvo 1 kg 900 cup. Disponible. No quedan de 500 g.")
        assertEquals(Disponibilidad.DISPONIBLE, r.disponibilidad)
        assertEquals(1.0, r.cantidad?.valorBase)
        assertEquals(900.0, r.precioUnitario)
    }

    @Test fun `fallo 8 - refinar la consulta conserva hasta`() {
        // Python: Estado no tenía campo `hasta`.
        val i = InterpreteConsulta(hoy = { LocalDate.of(2026, 12, 2) })
        val r = i.interpretar("arroz hasta el 5/12").refinar(i.interpretar("hasta 3000 cup"))
        assertEquals(LocalDate.of(2026, 12, 5), r.hasta)
        assertEquals(3000.0, r.precioMax)
        assertTrue(r.producto == "arroz")
    }
}
