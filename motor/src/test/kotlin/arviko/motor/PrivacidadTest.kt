package arviko.motor

import arviko.motor.extraccion.ExtractorOfertas
import arviko.motor.normalizacion.Privacidad
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class PrivacidadTest {
    @Test fun `quita menciones enlaces correos y telefonos`() {
        val t = "Arroz 5 kg 3000 cup. Escribir a @vendedor_colon o t.me/vendedor, llamar 5312 3456, +53 53123456, correo a.b@mail.com"
        val d = Privacidad.depurar(t)
        for (dato in listOf("@vendedor_colon", "t.me/vendedor", "5312 3456", "53123456", "a.b@mail.com")) assertFalse(dato in d, "queda $dato en: $d")
    }

    @Test fun `no toca precios cantidades ni fechas`() {
        assertEquals("Arroz 5 kg 3000 cup hasta el 5/12", Privacidad.depurar("Arroz 5 kg 3000 cup hasta el 5/12"))
    }

    @Test fun `la extraccion sobre texto depurado da la misma oferta`() {
        val ex = ExtractorOfertas()
        val original = "Pechuga 2 kg x 3600 cup, llamar al 53123456 o @pepe_ventas"
        val a = ex.extraerTexto(original)!!; val b = ex.extraerTexto(Privacidad.depurar(original))!!
        assertEquals(a.precio?.valor, b.precio?.valor)
        assertEquals(a.cantidad?.valorBase, b.cantidad?.valorBase)
        assertEquals(a.producto, b.producto)
    }
}
