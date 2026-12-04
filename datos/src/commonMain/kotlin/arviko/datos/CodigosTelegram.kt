package arviko.datos

/**
 * Reconoce el api_id y el api_hash de Telegram en un texto copiado de my.telegram.org, sin leer la
 * página: lo que el usuario copió. Admite «App api_id: 123 … App api_hash: abc…», solo los valores,
 * en cualquier orden y con saltos de línea. Kotlin puro para poder probarlo.
 */
object CodigosTelegram {
    data class Codigos(val apiId: Int?, val apiHash: String?) {
        val completos get() = apiId != null && apiHash != null
    }

    private val HASH = Regex("(?i)(?<![0-9a-f])([0-9a-f]{32})(?![0-9a-f])")
    private val ID_CON_ETIQUETA = Regex("(?i)api[_ ]?id\\D{0,12}(\\d{5,10})(?!\\d)")
    private val ID = Regex("(?<!\\d)(\\d{5,10})(?!\\d)")

    fun detectar(texto: String): Codigos {
        val hash = HASH.find(texto)?.groupValues?.get(1)?.lowercase()
        val sinHash = if (hash != null) texto.replace(hash, " ", ignoreCase = true) else texto
        val id = (ID_CON_ETIQUETA.find(sinHash) ?: ID.find(sinHash))?.groupValues?.get(1)?.toIntOrNull()?.takeIf { it >= 10_000 }
        return Codigos(id, hash)
    }
}
