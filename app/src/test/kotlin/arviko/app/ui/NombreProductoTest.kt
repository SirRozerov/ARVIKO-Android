package arviko.app.ui

import org.junit.Assert.assertEquals
import org.junit.Test

/** El nombre del producto en pantalla (captura de la 0.18: «Frijoles negro»). */
class NombreProductoTest {
    @Test fun concuerda_y_lleva_tildes() {
        assertEquals("Frijoles negros", nombreProducto("frijoles negro"))
        assertEquals("Teléfono Samsung A15", nombreProducto("telefono samsung a15"))
        assertEquals("Teléfono iPhone 13 Pro Max", nombreProducto("telefono iphone 13 pro max"))
        assertEquals("Azúcar", nombreProducto("azucar"))
        assertEquals("Muslo de pollo", nombreProducto("muslo de pollo"))
        assertEquals("Salchichas pollo", nombreProducto("salchichas pollo"))
        assertEquals("Toallas sanitarias", nombreProducto("toallas sanitarias"))
    }

    @Test fun titulo_con_lo_que_dice_el_anuncio() {
        assertEquals("Arroz guyanés", nombreProducto("arroz guyanes"))
        assertEquals("Queso gouda alemán vima", nombreProducto("queso gouda aleman vima"))
    }
}
