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

    enum class Campo { ID, HASH }

    /**
     * Lo que pasa al tocar «Pegar» en un campo. Si lo copiado trae los dos códigos se rellenan los dos;
     * si trae solo el del OTRO campo, [equivocado] = true para ofrecer moverlo a su sitio.
     */
    data class Pegado(val apiId: String?, val apiHash: String?, val equivocado: Boolean) {
        val vacio get() = apiId == null && apiHash == null
    }

    fun pegarEn(campo: Campo, texto: String): Pegado {
        val c = detectar(texto)
        val id = c.apiId?.toString()
        val equivocado = when (campo) {
            Campo.ID -> id == null && c.apiHash != null
            Campo.HASH -> c.apiHash == null && id != null
        }
        return Pegado(id, c.apiHash, equivocado)
    }

    /** Validación al momento, campo por campo (la misma regla que al guardar). */
    fun idValido(t: String) = t.trim().let { it.length in 5..10 && it.all(Char::isDigit) && (it.toLongOrNull() ?: 0) in 10_000..Int.MAX_VALUE.toLong() }
    fun hashValido(t: String) = HASH_SOLO.matches(t.trim())
    private val HASH_SOLO = Regex("(?i)[0-9a-f]{32}")
}
