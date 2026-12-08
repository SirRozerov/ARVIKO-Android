package arviko.app

import arviko.datos.CambioProducto
import arviko.datos.FilaOferta
import arviko.app.ui.esNueva
import arviko.app.ui.preguntasVendedor
import arviko.app.ui.precioEnCasa
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDateTime
import java.time.ZoneOffset

/** Ideas añadidas a la 0.21 (recientes, resumen, widget, «Nuevo hoy», preguntas, precio en casa). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = android.app.Application::class)
class Ideas021Test {
    private fun oferta(detalles: String = "", fecha: Long? = null, moneda: String = "CUP") = FilaOferta(
        ofertaId = 1, producto = "arroz", base = "arroz", variante = null, esCombo = false, categoria = "comida",
        precioCentimos = 300000, moneda = moneda, cantidadBase = null, unidadBase = null, cantidadOriginal = null, unidadOriginal = null,
        precioUnitario = null, disponibilidad = "DISPONIBLE", vigenteHasta = null, avisos = "", clusterId = null, grupo = "G",
        grupoId = 1, mensajeIdOrigen = 1, fechaDia = null, fechaHoraUtc = fecha, textoPurgado = false, esMedicamento = false,
        medicamentoControlado = false, tipo = "VENTA", indice = 0, huellaTexto = "h", chatIdOrigen = null, tipoOrigen = "public_supergroup",
        monedaSupuesta = false, precioDudoso = false, detalles = detalles)

    @Test fun recientesSinRepetirYConLimite() {
        var l = emptyList<String>()
        listOf("pollo", "aceite", "Pollo ", "arroz").forEach { l = Recientes.anadir(l, it, max = 3) }
        assertEquals(listOf("arroz", "Pollo", "aceite"), l)
        assertEquals(l, Recientes.anadir(l, "   "))
    }

    @Test fun resumenSoloConCambiosFuertes() {
        assertNull(ResumenSemanal.texto(listOf(CambioProducto("pollo", "CUP por lb", 900.0, 910.0, -1.1, 20))))
        val t = ResumenSemanal.texto(listOf(
            CambioProducto("pollo", "CUP por lb", 830.0, 900.0, -7.8, 20),
            CambioProducto("aceite", "CUP por l", 1050.0, 1000.0, 5.0, 12)))!!
        assertEquals("Esta semana en tus grupos: Pollo bajó 8 %, Aceite subió 5 %.", t)
    }

    @Test fun resumenElDomingoALasDiez() {
        val miercoles = LocalDateTime.of(2026, 12, 9, 15, 0)
        assertEquals(LocalDateTime.of(2026, 12, 13, 10, 0), miercoles.plus(ResumenSemanal.esperaHastaDomingo(miercoles)))
        val domingoTarde = LocalDateTime.of(2026, 12, 13, 11, 0)
        assertEquals(LocalDateTime.of(2026, 12, 20, 10, 0), domingoTarde.plus(ResumenSemanal.esperaHastaDomingo(domingoTarde)))
    }

    @Test fun widgetConPinNoEnsenaCifras() {
        val (_, valor) = WidgetTasa.texto(conPin = true, usd = 410.0, ciudad = "Habana")
        assertFalse(valor.any(Char::isDigit))
        assertEquals("Tasa de hoy · Habana" to "1 USD = 410 CUP", WidgetTasa.texto(false, 410.0, "Habana"))
    }

    @Test fun nuevoHoyEsDelMismoDia() {
        val ahora = LocalDateTime.of(2026, 12, 8, 22, 0).toEpochSecond(ZoneOffset.UTC)
        val manana = LocalDateTime.of(2026, 12, 8, 6, 0).toEpochSecond(ZoneOffset.UTC)
        val ayer = LocalDateTime.of(2026, 12, 7, 23, 0).toEpochSecond(ZoneOffset.UTC)
        assertTrue(esNueva(oferta(fecha = manana), ahora, ZoneOffset.UTC))
        assertFalse(esNueva(oferta(fecha = ayer), ahora, ZoneOffset.UTC))
    }

    @Test fun preguntasYPrecioEnCasa() {
        assertTrue("¿Sigue disponible?" in preguntasVendedor(oferta()))
        assertFalse(preguntasVendedor(oferta("DOMICILIO=Domicilio gratis")).any { it.startsWith("¿Tiene domicilio") })
        assertEquals(3500.0, precioEnCasa(oferta("DOMICILIO=Domicilio con costo (500)"))!!.total, 0.01)
        assertNull(precioEnCasa(oferta("DOMICILIO=Domicilio con costo (500)", moneda = "USD")))
    }
}
