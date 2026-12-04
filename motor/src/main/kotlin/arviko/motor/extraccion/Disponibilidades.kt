package arviko.motor.extraccion

import arviko.motor.modelo.Disponibilidad

/**
 * Disponibilidad declarada en el texto. Corrige dos problemas del proyecto Python:
 * - «no disponible» / «no está disponible» se reconocen como negativos (antes la
 *   palabra «disponible» bastaba para confirmar).
 * - Una negación sobre OTRA presentación («Disponible. No quedan de 500 g») no
 *   marca toda la oferta como agotada: se avisa como agotamiento parcial.
 */
object Disponibilidades {
    private val negativo = Regex(
        "\\b(?:agotad[oa]s?|ya no hay|no hay|se acabo|se acabaron|vendid[oa]s?|ya no quedan?|no quedan?|" +
            "sin existencias?|no (?:esta|estan) disponibles?|no disponibles?|ya no tengo|no tengo|no tenemos|" +
            "fuera de stock|sin stock)\\b"
    )
    private val reservado = Regex("\\breservad[oa]s?\\b|\\bapartad[oa]s?\\b")
    private val positivo = Regex("\\b(?:disponibles?|hay|quedan|queda|tengo|tenemos|en existencia|a la venta|en stock|ya llego|llegaron)\\b")
    /**
     * «No hay problema», «no hay rebaja», «no tengo cambio»: la negación no habla del
     * producto. Se neutralizan antes de buscar negaciones y afirmaciones.
     */
    private val negacionAjena = Regex(
        "\\bno (?:hay|tengo|tenemos|doy|hago)\\s+(?:problemas?|rebajas?|descuentos?|cambios?|vuelto|garantia|devolucion(?:es)?|" +
            "envios?|mensajeria|domicilio|regateo|credito|fiado|prisa|apuro|transferencias?|negociacion)\\b"
    )
    /** Negación seguida de una presentación concreta: «no quedan de 500 g», «vendido el de 5 kg». */
    private val negacionParcial = Regex("^\\s*(?:(?:el|la|los|las)\\s+)?(?:de|en)\\s+\\d[\\d.,/]*\\s*\\p{L}*")

    /**
     * @param tramosParciales zonas del texto que describen una presentación agotada; las
     *   cantidades que caen dentro no son la cantidad de la oferta.
     */
    data class Resultado(
        val disponibilidad: Disponibilidad,
        val avisos: List<String>,
        val tramosParciales: List<arviko.motor.modelo.Tramo> = emptyList(),
    )

    fun analizar(texto: String): Resultado {
        val avisos = mutableListOf<String>()
        val neutro = negacionAjena.replace(texto) { " ".repeat(it.value.length) }
        val negaciones = negativo.findAll(neutro).toList()
        val parcialesTramos = negaciones.mapNotNull { m ->
            negacionParcial.find(neutro.substring(m.range.last + 1))?.let {
                arviko.motor.modelo.Tramo(m.range.first, m.range.last + 1 + it.range.last + 1)
            }
        }
        val totales = negaciones.filter { m -> parcialesTramos.none { it.inicio == m.range.first } }
        val parciales = parcialesTramos.size
        // Quitamos las negaciones para que «no hay» no cuente como «hay».
        val sinNegaciones = negaciones.fold(neutro) { acc, m -> acc.replaceRange(m.range, " ".repeat(m.value.length)) }
        val hayPositivo = positivo.containsMatchIn(sinNegaciones)
        if (parciales > 0) avisos += "agotada al menos una presentación (negación sobre otra cantidad)"
        val disponibilidad = when {
            totales.isNotEmpty() -> {
                if (hayPositivo) avisos += "señales contradictorias de disponibilidad: prevalece la negativa"
                Disponibilidad.NO_DISPONIBLE
            }
            reservado.containsMatchIn(neutro) -> Disponibilidad.RESERVADO
            hayPositivo -> Disponibilidad.DISPONIBLE
            else -> Disponibilidad.NO_DECLARADA
        }
        return Resultado(disponibilidad, avisos, parcialesTramos)
    }
}
