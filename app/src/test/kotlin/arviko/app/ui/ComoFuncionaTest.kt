package arviko.app.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** «¿Cómo funciona?»: la guía va paso a paso y se puede volver atrás y cerrar. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = android.app.Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ComoFuncionaTest {
    @get:Rule val regla = createComposeRule()

    @Test fun pasoAPasoHastaEntendido() {
        var cerrada = false
        val pasos = Ayuda.LISTA.pasos(conTelegram = false)
        regla.setContent { GuiaComoFunciona("Lista de la compra", pasos) { cerrada = true } }
        regla.onNodeWithText(pasos[0].titulo).assertIsDisplayed()
        regla.onNodeWithText("Siguiente").performClick()
        regla.onNodeWithText(pasos[1].titulo).assertIsDisplayed()
        regla.onNodeWithText("Atrás").performClick()
        regla.onNodeWithText(pasos[0].titulo).assertIsDisplayed()
        regla.onNodeWithText("Siguiente").performClick()
        regla.onNodeWithText("Entendido").performClick()
        assertTrue(cerrada)
    }

    @Test fun todasLasPantallasTienenGuia() {
        Ayuda.entries.forEach { a -> assertTrue(a.name, a.pasos(conTelegram = true).isNotEmpty() && a.pasos(conTelegram = false).isNotEmpty()) }
    }
}
