package arviko.app.ui

import androidx.compose.material3.Text
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import arviko.motor.reglas.Detalle
import arviko.motor.reglas.TipoDetalle
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Arreglos de la 0.18.1: tarjeta de versión, desplegables de Ajustes y etiqueta de presentación. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = android.app.Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class Ajustes018Test {
    @get:Rule val regla = createComposeRule()

    @Test fun tarjetaDeVersion() {
        regla.setContent { TarjetaVersion("0.18.1-prueba") }
        regla.onNodeWithText("ARVIKO Shop").assertIsDisplayed()
        regla.onNodeWithText("Versión 0.18.1 · beta").assertIsDisplayed()
        regla.onNodeWithText("  Buscar actualizaciones", substring = true).assertIsDisplayed()
    }

    @Test fun seccionSeAbreYSeCierra() {
        var abierta: String? = null
        regla.setContent {
            SeccionAjustes("Apariencia", null, "", "", abierta, { abierta = it }) { Text("Contenido de prueba") }
        }
        regla.onNodeWithText("Contenido de prueba").assertDoesNotExist()
        regla.onNodeWithText("Apariencia").performClick()
        regla.waitForIdle()
        // El estado vive fuera: se vuelve a componer con la sección abierta.
        regla.runOnIdle { assert(abierta == "Apariencia") }
    }

    @Test fun etiquetaDePresentacion() {
        regla.setContent { EtiquetaDetalle(Detalle(TipoDetalle.PRESENTACION, "Paquete sellado")) }
        regla.onNodeWithText("Paquete sellado", substring = true).assertIsDisplayed()
    }
}
