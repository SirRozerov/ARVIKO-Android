package arviko.motor.normalizacion

import java.text.Normalizer

/**
 * Limpieza de texto. Regla clave (corrige el fallo de desplazamientos del proyecto
 * Python): todas las expresiones regulares del extractor trabajan sobre el MISMO
 * texto devuelto por [normalizar], nunca sobre el original. Así las posiciones de
 * cantidades y precios son comparables entre sí aunque el original tenga emojis.
 */
object Texto {
    private val marcasDiacriticas = Regex("\\p{Mn}+")
    private val espacios = Regex("\\s+")
    private val PULGADAS = Regex("(\\d)\\s*(?:″|′′|′|\"|”)")
    // Se conservan letras, dígitos, ñ, $, €, y los signos útiles para números y fechas.
    private val noPermitidos = Regex("[^a-z0-9ñ$€.,/:%\\-\\n ]")
    // Punto o coma que no está entre dígitos: puntuación de frase.
    private val finDeFrase = Regex("[.!?]+(?=\\s|$)")
    private val puntuacionSuelta = Regex("(?<!\\d)[.,:]|[.,:](?!\\d)")

    fun sinAcentos(texto: String): String {
        // Protegemos la ñ antes de descomponer.
        val protegido = texto.replace('ñ', '\u0001').replace('Ñ', '\u0002')
        val sin = Normalizer.normalize(protegido, Normalizer.Form.NFD).replace(marcasDiacriticas, "")
        return sin.replace('\u0001', 'ñ').replace('\u0002', 'Ñ')
    }

    /**
     * Minúsculas, sin acentos, sin emojis ni decoración. Conserva saltos de línea
     * porque separan productos en publicaciones con varias ofertas.
     */
    fun normalizar(texto: String): String {
        if (texto.isBlank()) return ""
        // NFKC convierte las letras y dígitos «decorativos» que se usan en Telegram
        // (𝐀𝐫𝐫𝐨𝐳 𝟓, dígitos de ancho completo ５) en caracteres normales.
        val compatible = Normalizer.normalize(texto, Normalizer.Form.NFKC)
        val lineas = sinAcentos(compatible).lowercase()
            .replace('\r', '\n')
            // «TV 32″»: el símbolo de pulgadas se perdería al limpiar; se escribe «pulg».
            .replace(PULGADAS, "$1 pulg ")
            .replace('•', '\n').replace('▪', '\n').replace('✅', '\n')
            // Un punto, «!» o «?» seguido de espacio cierra una frase: se trata como salto de
            // línea para que «Hay arroz. No hay frijoles.» sean dos segmentos. El punto
            // entre dígitos (1.500) no se toca.
            .replace(finDeFrase, "\n")
            .split('\n')
            .map { linea ->
                linea.replace(noPermitidos, " ")
                    .replace(puntuacionSuelta, " ")
                    .replace(espacios, " ")
                    .trim()
            }
            .filter { it.isNotEmpty() }
        return lineas.joinToString("\n")
    }

    /** Tokens de palabra (sin números sueltos de puntuación). */
    fun tokens(textoNormalizado: String): List<String> =
        textoNormalizado.split(' ', '\n', '/', '-').map { it.trim('.', ',', ':') }.filter { it.isNotEmpty() }
}
