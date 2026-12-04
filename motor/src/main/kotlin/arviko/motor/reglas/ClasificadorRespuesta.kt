package arviko.motor.reglas

import arviko.motor.normalizacion.Texto

enum class TipoRespuesta { CONFIRMACION, SIN_DISPONIBILIDAD, OFERTA_MODIFICADA, AMBIGUA, SIN_RESPUESTA }

data class Clasificacion(val tipo: TipoRespuesta, val motivo: String)

/**
 * Clasifica la respuesta de un vendedor (port de `seguimiento.clasificar`).
 *
 * Corrección principal: en Python «no disponible» contenía «disponible» y se tomaba
 * como confirmación. Aquí las negaciones se buscan primero y se BORRAN del texto antes
 * de buscar afirmaciones; además «no» a dos palabras o menos de una afirmación la anula.
 *
 * Regla heredada: una confirmación NO cambia la disponibilidad de la oferta; solo se
 * registra. Verificar sigue siendo tarea de una persona.
 */
object ClasificadorRespuesta {
    private val negativas = Regex(
        "\\b(?:ya no (?:hay|tengo|queda|quedan|me queda|me quedan)|no (?:lo |la |los |las )?tengo|no (?:hay|queda|quedan|me queda|me quedan)|ya no|se acabo|se acabaron|" +
            "agotad[oa]s?|vendid[oa]s?|no (?:esta|estan) disponibles?|no disponibles?|no dispongo|nada|sin existencia)\\b"
    )
    private val modificada = Regex(
        "\\b(?:pero (?:sale|esta|cuesta|ahora|es)|ahora (?:esta|sale|cuesta)|subio|cambio el precio|solo queda|solo quedan|" +
            "te lo dejo en|te la dejo en|nuevo precio|ahora en|mas caro|mas barato)\\b"
    )
    private val ambiguas = Regex("\\b(?:despues|luego|manana|averiguo|no se|pregunto|quizas|creo que|tal vez|deja ver|te aviso|ahorita)\\b")
    private val afirmativas = Regex("\\b(?:si|claro|confirmado|dale|tengo|disponible|disponibles|hay|queda|quedan|ok|okey|listo)\\b")
    private val negacionCercana = Regex("\\bno\\s+(?:\\p{L}+\\s+){0,2}$")

    fun clasificar(texto: String?): Clasificacion {
        if (texto.isNullOrBlank()) return Clasificacion(TipoRespuesta.SIN_RESPUESTA, "respuesta vacía")
        val t = Texto.normalizar(texto).replace('\n', ' ')
        if (t.isBlank()) return Clasificacion(TipoRespuesta.AMBIGUA, "solo emojis o símbolos")
        val hayNegativa = negativas.containsMatchIn(t)
        val hayModificada = modificada.containsMatchIn(t)
        val sinNegativas = negativas.replace(t) { " ".repeat(it.value.length) }
        val afirmacionesValidas = afirmativas.findAll(sinNegativas).filter { m ->
            !negacionCercana.containsMatchIn(t.substring(0, m.range.first))
        }.toList()
        val hayAfirmativa = afirmacionesValidas.isNotEmpty()

        return when {
            hayNegativa && hayAfirmativa && !hayModificada ->
                Clasificacion(TipoRespuesta.AMBIGUA, "mezcla de afirmación y negación")
            hayNegativa && !hayModificada -> Clasificacion(TipoRespuesta.SIN_DISPONIBILIDAD, "negación explícita")
            hayModificada -> Clasificacion(TipoRespuesta.OFERTA_MODIFICADA, "cambio de precio o cantidad")
            ambiguas.containsMatchIn(t) -> Clasificacion(TipoRespuesta.AMBIGUA, "respuesta aplazada o insegura")
            hayAfirmativa -> Clasificacion(TipoRespuesta.CONFIRMACION, "afirmación sin negación")
            else -> Clasificacion(TipoRespuesta.AMBIGUA, "no se reconoce la intención")
        }
    }
}
