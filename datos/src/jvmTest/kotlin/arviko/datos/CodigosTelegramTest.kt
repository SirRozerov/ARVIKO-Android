package arviko.datos

import kotlin.test.Test
import kotlin.test.assertEquals

class CodigosTelegramTest {
    private val h = "0123456789abcdef0123456789ABCDEF"
    @Test fun `reconoce los codigos copiados de varias formas`() {
        assertEquals(CodigosTelegram.Codigos(12345678, h.lowercase()), CodigosTelegram.detectar("App api_id:\n12345678\nApp api_hash:\n$h"))
        assertEquals(CodigosTelegram.Codigos(12345678, h.lowercase()), CodigosTelegram.detectar("$h 12345678"))
        // El número de teléfono no se toma por el api_id si hay etiqueta.
        assertEquals(9876543, CodigosTelegram.detectar("+53 55512345\napi_id 9876543\napi_hash $h").apiId)
    }
    @Test fun `dice cual falta`() {
        assertEquals(CodigosTelegram.Codigos(null, h.lowercase()), CodigosTelegram.detectar("api_hash: $h"))
        assertEquals(CodigosTelegram.Codigos(1234567, null), CodigosTelegram.detectar("App api_id: 1234567"))
        assertEquals(false, CodigosTelegram.detectar("hola").completos)
    }
    @Test fun `pegar en cada campo y avisar si va en el otro`() {
        val id = CodigosTelegram.Campo.ID; val hs = CodigosTelegram.Campo.HASH
        assertEquals(CodigosTelegram.Pegado("1234567", null, false), CodigosTelegram.pegarEn(id, " 1234567 "))
        assertEquals(CodigosTelegram.Pegado(null, h.lowercase(), true), CodigosTelegram.pegarEn(id, h))
        assertEquals(CodigosTelegram.Pegado("1234567", null, true), CodigosTelegram.pegarEn(hs, "1234567"))
        assertEquals(CodigosTelegram.Pegado("1234567", h.lowercase(), false), CodigosTelegram.pegarEn(hs, "api_id 1234567 api_hash $h"))
        assertEquals(true, CodigosTelegram.pegarEn(id, "hola").vacio)
    }
    @Test fun `validacion al momento`() {
        assertEquals(true, CodigosTelegram.idValido("1234567"))
        assertEquals(false, CodigosTelegram.idValido("123"))
        assertEquals(false, CodigosTelegram.idValido("12a4567"))
        assertEquals(true, CodigosTelegram.hashValido(h))
        assertEquals(false, CodigosTelegram.hashValido(h.drop(1)))
        assertEquals(false, CodigosTelegram.hashValido(h.dropLast(1) + "g"))
    }
}
