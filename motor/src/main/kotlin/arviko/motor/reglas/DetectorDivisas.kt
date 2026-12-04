package arviko.motor.reglas

/**
 * Compraventa de divisas («compro USD a 930», «vendo 1000 usd a 990», «euro --- 1020»).
 *
 * Decisión del proyecto (2 dic 2026): las divisas son un producto más. Se venden a cambio de
 * moneda nacional, así que la tasa se interpreta en CUP por 1 unidad de la divisa (se
 * marca como supuesto). Solo se aplica cuando la publicación no habla de otro producto:
 * en «Samsung A15 en 180 USD», USD es la moneda del precio, no lo que se vende.
 */
object DetectorDivisas {
    data class Tasa(val divisa: String, val nombre: String, val tasa: Double?, val inicio: Int, val fin: Int)

    private val NOMBRES = linkedMapOf(
        "usd" to "dolar (usd)", "dolar" to "dolar (usd)", "dolares" to "dolar (usd)", "dolare" to "dolar (usd)", "fula" to "dolar (usd)", "fulas" to "dolar (usd)",
        "euro" to "euro", "euros" to "euro", "eur" to "euro",
        "mlc" to "mlc",
        "zelle" to "zelle",
    )
    private val CODIGO = mapOf("dolar (usd)" to "USD", "euro" to "EUR", "mlc" to "MLC", "zelle" to "ZELLE")
    private val alternativa = NOMBRES.keys.sortedByDescending { it.length }.joinToString("|")
    /** «usd a 930», «usd --- 862», «usd: $910», «euros 1020». */
    private val divisaYTasa = Regex("\\b($alternativa)\\b[\\s:$\\-]*(?:a|en|al|x|por)?[\\s:$\\-]*(\\d{2,4})(?![\\d.,]|\\s*(?:usd|dolares?|euros?|mlc)\\b)")
    /** «930 el usd», «$910 x dolar». */
    private val tasaYDivisa = Regex("(?<![\\d.,])\\$?(\\d{2,4})\\s*(?:cup|mn|pesos)?\\s*(?:x|por|el|cada|la)\\s+($alternativa)\\b")
    private val soloDivisa = Regex("\\b(?:compro|vendo|cambio|compra|venta|cambiamos|compramos|vendemos)\\b[^\\n]{0,20}?\\b($alternativa)\\b")
    private const val TASA_MINIMA = 50.0
    private const val TASA_MAXIMA = 5_000.0

    /** Divisas que la publicación compra o vende, con la primera tasa plausible de cada una. */
    fun buscar(texto: String): List<Tasa> {
        val porDivisa = linkedMapOf<String, Tasa>()
        fun anotar(clave: String, valor: String?, inicio: Int, fin: Int) {
            val nombre = NOMBRES.getValue(clave)
            val tasa = valor?.toDoubleOrNull()?.takeIf { it in TASA_MINIMA..TASA_MAXIMA }
            val previa = porDivisa[nombre]
            if (previa == null || (previa.tasa == null && tasa != null)) porDivisa[nombre] = Tasa(CODIGO.getValue(nombre), nombre, tasa, inicio, fin)
        }
        divisaYTasa.findAll(texto).forEach { anotar(it.groupValues[1], it.groupValues[2], it.range.first, it.range.last + 1) }
        tasaYDivisa.findAll(texto).forEach { anotar(it.groupValues[2], it.groupValues[1], it.range.first, it.range.last + 1) }
        soloDivisa.findAll(texto).forEach { anotar(it.groupValues[1], null, it.range.first, it.range.last + 1) }
        // Si no hay ninguna tasa ni verbo de compraventa, no es un anuncio de divisas.
        return porDivisa.values.toList()
    }

    const val AVISO = "divisa: la tasa se entiende en CUP por 1 unidad (supuesto)"
}
