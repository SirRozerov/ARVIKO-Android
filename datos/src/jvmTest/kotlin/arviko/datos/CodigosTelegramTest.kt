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
}
