package arviko.app.telegram

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.text.input.KeyboardType
import arviko.app.ui.Escena
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Guía de claves y de entrada a Telegram, probadas sin teléfono y sin red (Robolectric). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = android.app.Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE) // ARVIKO se dibuja con mapas de bits reales.
class GuiasTelegramTest {
    @get:Rule val regla = createComposeRule()

    @Test fun campoVacioMuestraAyudaYPegar() {
        var pegado = false
        regla.setContent {
            AsistenteClaves.Campo("App api_id", "Solo números", "", valido = false, teclado = KeyboardType.Number,
                alCambiar = {}, alPegar = { pegado = true })
        }
        regla.onNodeWithText("Solo números").assertIsDisplayed()
        regla.onNodeWithText("Pegar api_id").performClick()
        assertTrue(pegado)
    }

    @Test fun campoValidoMuestraCorrecto() {
        regla.setContent {
            AsistenteClaves.Campo("App api_id", "Solo números", "1234567", valido = true, teclado = KeyboardType.Number,
                alCambiar = {}, alPegar = {})
        }
        regla.onNodeWithText("Correcto").assertIsDisplayed()
    }

    @Test fun escribirEnElCampoLlegaAlEstado() {
        var valor = ""
        regla.setContent {
            AsistenteClaves.Campo("App api_hash", "32 letras y números", valor, valido = false, teclado = KeyboardType.Ascii,
                alCambiar = { valor = it }, alPegar = {})
        }
        regla.onNodeWithText("App api_hash").performTextInput("abc")
        assertEquals("abc", valor)
    }

    @Test fun guiaEntradaMuestraElPasoOElError() {
        regla.setContent { Telegram.GuiaEntrada(null, Escena.SALUDO, "Escribe tu número") }
        regla.onNodeWithText("Escribe tu número").assertIsDisplayed()
    }

    @Test fun guiaEntradaConErrorLoMuestraEnLugarDelPaso() {
        regla.setContent { Telegram.GuiaEntrada("Código incorrecto", Escena.SALUDO, "Escribe el código") }
        regla.onNodeWithText("Código incorrecto").assertIsDisplayed()
        regla.onNodeWithText("Escribe el código").assertDoesNotExist()
    }
}
