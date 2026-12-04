package arviko.datos

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Lectura de Telegram cortada: lo que falta se apunta por tramos y se retoma (0.16). */
class PendienteTest {
    @Test fun `lee el formato por tramos y el antiguo`() {
        assertEquals(Pendiente(1000, listOf(Triple(900L, 500L, 77L), Triple(500L, 100L, 33L))),
            Pendiente.leer("v2;1000;900:500:77;500:100:33"))
        assertEquals(Pendiente(1000, listOf(Triple(1000L, 100L, 55L))), Pendiente.leer("1000,55,100"))
        assertNull(Pendiente.leer(null)); assertNull(Pendiente.leer("basura"))
        // Un tramo mal escrito se ignora; el resto vale.
        assertEquals(1, Pendiente.leer("v2;1000;900:500:77;x:y")!!.tramos.size)
    }
}
