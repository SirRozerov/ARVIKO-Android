package arviko.motor.extraccion

import arviko.motor.modelo.Tramo

/** Número encontrado en el texto normalizado. */
data class NumeroDetectado(val valor: Double, val tramo: Tramo, val bruto: String, val conMultiplicador: Boolean)

/**
 * Lectura de números escritos de forma informal: 250 · 1.500 · 1,500 · 2,5 · 2k · 2.5k · 2k5 · 1.5 mil.
 *
 * Diferencia importante con `extraer.py`: el sufijo «k» solo cuenta si NO va seguido de
 * otra letra. Así «5 kg» nunca se lee como 5 000.
 */
object Numeros {
    /** Compilada una vez (antes se compilaba en cada número: lento al leer muchos grupos). */
    private val MILES = Regex("\\d{1,3}(?:[.,]\\d{3})+")

    /** Miles y decimales con separadores distintos (1.425,50 · 1,425.50), miles solos (1.500) o decimal simple (2,5). */
    const val NUMERO = "\\d{1,3}(?:\\.\\d{3})+,\\d{1,2}|\\d{1,3}(?:,\\d{3})+\\.\\d{1,2}|\\d{1,3}(?:[.,]\\d{3})+|\\d+(?:[.,]\\d{1,2})?"

    /** Número no pegado a letras por delante (descarta «a15», «x3»). */
    private val patron = Regex(
        "(?<![\\p{L}\\d.,])($NUMERO)(?:\\s*(k(?![a-z])(\\d)?|mil(?![a-z])))?(?![\\d])"
    )

    fun buscar(texto: String): List<NumeroDetectado> = patron.findAll(texto).mapNotNull { m ->
        val bruto = m.groupValues[1]
        val base = aNumero(bruto) ?: return@mapNotNull null
        val sufijo = m.groupValues[2]
        val decimaK = m.groupValues[3]
        val valor = when {
            sufijo.isEmpty() -> base
            decimaK.isNotEmpty() -> (base + decimaK.toInt() / 10.0) * 1000.0
            else -> base * 1000.0
        }
        NumeroDetectado(valor, Tramo(m.range.first, m.range.last + 1), m.value, sufijo.isNotEmpty())
    }.toList()

    /** '1.500' y '1,500' -> 1500 (tres cifras tras el separador = miles); '2,5' -> 2.5. */
    fun aNumero(bruto: String): Double? {
        val t = bruto.trim()
        if ('.' in t && ',' in t) {
            // El último separador es el decimal: 1.425,50 -> 1425.50; 1,425.50 -> 1425.50.
            val decimal = if (t.lastIndexOf(',') > t.lastIndexOf('.')) ',' else '.'
            val miles = if (decimal == ',') "." else ","
            return t.replace(miles, "").replace(decimal, '.').toDoubleOrNull()
        }
        if (MILES.matches(t)) return t.replace(".", "").replace(",", "").toDoubleOrNull()
        return t.replace(',', '.').toDoubleOrNull()
    }
}
