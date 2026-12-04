package arviko.motor.extraccion

import java.time.DateTimeException
import java.time.LocalDate

/** Fecha encontrada en un texto, con su grado de certeza. */
data class FechaDetectada(
    val fecha: LocalDate?,
    val textoOriginal: String,
    val ambigua: Boolean,
    val nota: String,
)

/**
 * Interpretación prudente de fechas en español.
 *
 * Convención local: dd/mm. Reglas:
 * - «5/12» -> 5 de diciembre (se anota que se asumió dd/mm).
 * - «12/25» no puede ser dd/mm: se interpreta como mm/dd y se marca AMBIGUA.
 * - «31/02» -> fecha inválida, `fecha = null`.
 * - Sin año: se usa el año de referencia; si la fecha cae más de 180 días en el pasado,
 *   se entiende el año siguiente (publicación de diciembre que habla de «5/1»).
 * - «hasta el 15» (solo día) -> mes de referencia, marcada AMBIGUA.
 */
object Fechas {
    private val MESES = mapOf(
        "enero" to 1, "febrero" to 2, "marzo" to 3, "abril" to 4, "mayo" to 5, "junio" to 6, "julio" to 7,
        "agosto" to 8, "septiembre" to 9, "setiembre" to 9, "octubre" to 10, "noviembre" to 11, "diciembre" to 12,
    )
    private val patronIso = Regex("(?<!\\d)(\\d{4})-(\\d{2})-(\\d{2})(?!\\d)")
    private val patronBarra = Regex("(?<![\\d/])(\\d{1,2})[/-](\\d{1,2})(?:[/-](\\d{2,4}))?(?![\\d/])")
    private val patronTexto = Regex("\\b(\\d{1,2})\\s+de\\s+(${MESES.keys.joinToString("|")})(?:\\s+(?:de|del)\\s+(\\d{4}))?\\b")
    private val patronSoloDia = Regex("\\bhasta el\\s+(\\d{1,2})(?![\\d/.,]|\\s+de\\s+[a-z])")
    private val patronRelativo = Regex("\\b(pasado ma[nñ]ana|ma[nñ]ana|hoy|ayer|anteayer)\\b")

    fun buscar(textoNormalizado: String, referencia: LocalDate): List<FechaDetectada> {
        val salida = mutableListOf<Pair<Int, FechaDetectada>>()
        val ocupados = mutableListOf<IntRange>()
        fun libre(r: IntRange) = ocupados.none { it.first <= r.last && r.first <= it.last }

        patronIso.findAll(textoNormalizado).forEach { m ->
            ocupados += m.range
            val (a, mes, d) = m.destructured
            salida += m.range.first to crear(a.toInt(), mes.toInt(), d.toInt(), m.value, false, "fecha ISO")
        }
        patronTexto.findAll(textoNormalizado).filter { libre(it.range) }.forEach { m ->
            ocupados += m.range
            val dia = m.groupValues[1].toInt()
            val mes = MESES.getValue(m.groupValues[2])
            val anio = m.groupValues[3].toIntOrNull()
            salida += m.range.first to (if (anio != null) crear(anio, mes, dia, m.value, false, "fecha con mes escrito")
            else sinAnio(dia, mes, referencia, m.value, false, "fecha con mes escrito, año deducido"))
        }
        patronBarra.findAll(textoNormalizado).filter { libre(it.range) }.forEach { m ->
            ocupados += m.range
            salida += m.range.first to interpretarBarra(m, referencia)
        }
        patronSoloDia.findAll(textoNormalizado).filter { libre(it.range) }.forEach { m ->
            ocupados += m.range
            val dia = m.groupValues[1].toInt()
            salida += m.range.first to sinAnio(dia, referencia.monthValue, referencia, m.value, true,
                "solo se indica el día: se asume el mes de la publicación")
        }
        patronRelativo.findAll(textoNormalizado).filter { libre(it.range) }.forEach { m ->
            // El texto normalizado conserva la ñ: «mañana» y «manana» valen igual.
            val fecha = when (m.value.replace('ñ', 'n')) {
                "hoy" -> referencia
                "manana" -> referencia.plusDays(1)
                "pasado manana" -> referencia.plusDays(2)
                "ayer" -> referencia.minusDays(1)
                else -> referencia.minusDays(2)
            }
            salida += m.range.first to FechaDetectada(fecha, m.value, false, "fecha relativa a la publicación")
        }
        return salida.sortedBy { it.first }.map { it.second }
    }

    private fun interpretarBarra(m: MatchResult, referencia: LocalDate): FechaDetectada {
        val a = m.groupValues[1].toInt()
        val b = m.groupValues[2].toInt()
        val anioBruto = m.groupValues[3]
        val anio = when {
            anioBruto.isEmpty() -> null
            anioBruto.length == 2 -> 2000 + anioBruto.toInt()
            else -> anioBruto.toInt()
        }
        val (dia, mes, ambigua, nota) = when {
            b in 1..12 -> Cuadrupla(a, b, false, "se asume dd/mm (convención local)")
            a in 1..12 && b in 13..31 -> Cuadrupla(b, a, true, "no encaja como dd/mm: se interpreta mm/dd")
            else -> return FechaDetectada(null, m.value, true, "fecha imposible")
        }
        return if (anio != null) crear(anio, mes, dia, m.value, ambigua, nota)
        else sinAnio(dia, mes, referencia, m.value, ambigua, "$nota; año deducido")
    }

    private data class Cuadrupla(val dia: Int, val mes: Int, val ambigua: Boolean, val nota: String)

    private fun sinAnio(dia: Int, mes: Int, ref: LocalDate, texto: String, ambigua: Boolean, nota: String): FechaDetectada {
        val estaAnio = crear(ref.year, mes, dia, texto, ambigua, nota)
        val f = estaAnio.fecha ?: return estaAnio
        return if (f.isBefore(ref.minusDays(180))) crear(ref.year + 1, mes, dia, texto, ambigua, nota) else estaAnio
    }

    private fun crear(anio: Int, mes: Int, dia: Int, texto: String, ambigua: Boolean, nota: String): FechaDetectada =
        try {
            FechaDetectada(LocalDate.of(anio, mes, dia), texto, ambigua, nota)
        } catch (e: DateTimeException) {
            FechaDetectada(null, texto, true, "fecha imposible")
        }
}
