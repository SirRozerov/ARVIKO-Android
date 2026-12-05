package arviko.app.ui

import androidx.compose.material3.Text
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Pruebas de pantalla sin teléfono (Robolectric). Sin la clase de la app: no abre la base cifrada. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = android.app.Application::class)
class AjustesYModoFacilTest {
    @get:Rule val regla = createComposeRule()

    @Test fun modoFacilSoloSeOfreceConLetraGrandeYUnaVez() {
        assertTrue(ofrecerModoFacil(activo = false, yaOfrecido = false, letraSistema = 1.3f))
        assertFalse(ofrecerModoFacil(activo = false, yaOfrecido = false, letraSistema = 1.15f))
        assertFalse(ofrecerModoFacil(activo = false, yaOfrecido = true, letraSistema = 2f))
        assertFalse(ofrecerModoFacil(activo = true, yaOfrecido = false, letraSistema = 2f))
    }

    @Test fun seccionOcultaNoSaleSinBuscar() {
        regla.setContent {
            SeccionAjustes("Copias de seguridad", null, "respaldo", filtro = "", abierta = null, alAbrir = {}, oculta = true) { Text("dentro") }
            SeccionAjustes("Apariencia", null, "tema", filtro = "", abierta = null, alAbrir = {}) { Text("tema") }
        }
        regla.onNodeWithText("Copias de seguridad").assertDoesNotExist()
        regla.onNodeWithText("Apariencia").assertIsDisplayed()
    }

    @Test fun seccionOcultaSaleAlBuscarlaYSinTildes() {
        regla.setContent {
            SeccionAjustes("Búsqueda y datos", null, "importar", filtro = "busqueda", abierta = null, alAbrir = {}, oculta = true) { Text("dentro") }
        }
        regla.onNodeWithText("Búsqueda y datos").assertIsDisplayed()
        regla.onNodeWithText("dentro").assertIsDisplayed()
    }

    @Test fun tocarSeccionLaAbre() {
        var abierta: String? = null
        regla.setContent {
            SeccionAjustes("Alertas", null, "", filtro = "", abierta = null, alAbrir = { abierta = it }) { Text("dentro") }
        }
        regla.onNodeWithText("Alertas").performClick()
        assertEquals("Alertas", abierta)
    }
}
