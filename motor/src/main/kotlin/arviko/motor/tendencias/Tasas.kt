package arviko.motor.tendencias

import kotlin.math.abs

/** Un anuncio con su precio de un día. [clave] identifica el anuncio (huella del texto): repetido el mismo día cuenta una vez. */
data class PuntoPrecio(val dia: Long, val valor: Double, val clave: String)

/** Precio de referencia: mediana de anuncios distintos, sin valores absurdos. */
data class Referencia(
    /** Último día incluido (epochDay). */
    val dia: Long,
    val mediana: Double,
    val minimo: Double,
    val maximo: Double,
    val anuncios: Int,
    /** Días que hizo falta juntar para llegar al mínimo de anuncios (1 = solo ese día). */
    val dias: Int,
)

/**
 * Tasa del dólar y tendencias de precios, calculadas SOLO con los anuncios de los grupos del
 * usuario (decisión del proyecto, 3 dic 2026). No existe un «precio exacto»: se da una referencia
 * (mediana) con cuántos anuncios la respaldan, y nada si hay muy pocos.
 */
object Tasas {
    /** Por debajo de esto no se da cifra («Pocos datos»). */
    const val MINIMO_ANUNCIOS = 5
    /** Si el día tiene pocos anuncios, se juntan hasta tantos días hacia atrás. */
    const val MAXIMO_DIAS = 3
    /** Fuera de [mediana / FACTOR, mediana × FACTOR] es un valor absurdo (error de lectura o de tecleo). */
    const val FACTOR = 1.6

    fun mediana(v: List<Double>): Double {
        val s = v.sorted()
        return if (s.size % 2 == 1) s[s.size / 2] else (s[s.size / 2 - 1] + s[s.size / 2]) / 2.0
    }

    /** Un valor por anuncio distinto, sin los absurdos. */
    fun limpiar(puntos: List<PuntoPrecio>): List<Double> {
        val unicos = puntos.distinctBy { it.dia to it.clave }.map { it.valor }.filter { it > 0 }
        if (unicos.size < 3) return unicos
        val m = mediana(unicos)
        return unicos.filter { it >= m / FACTOR && it <= m * FACTOR }
    }

    /**
     * Referencia del día más reciente con datos que no pase de [hasta]. Si ese día tiene menos
     * de [minimo] anuncios, junta los días anteriores (hasta [MAXIMO_DIAS]). Null = pocos datos.
     */
    fun referencia(puntos: List<PuntoPrecio>, hasta: Long, minimo: Int = MINIMO_ANUNCIOS): Referencia? {
        val ultimo = puntos.filter { it.dia <= hasta }.maxOfOrNull { it.dia } ?: return null
        for (dias in 1..MAXIMO_DIAS) {
            val ventana = puntos.filter { it.dia in (ultimo - dias + 1)..ultimo }
            val v = limpiar(ventana)
            if (v.size >= minimo) return Referencia(ultimo, mediana(v), v.min(), v.max(), v.size, dias)
        }
        return null
    }

    /** Referencia de hoy y la del día anterior a ella, para la flecha de subida o bajada. */
    fun hoyYAntes(puntos: List<PuntoPrecio>, hoy: Long): Pair<Referencia?, Referencia?> {
        val actual = referencia(puntos, hoy) ?: return null to null
        return actual to referencia(puntos, actual.dia - 1)
    }

    /** Mediana por día (con los anuncios que haya ese día) para el gráfico; null si ese día no hubo ninguno. */
    fun serie(puntos: List<PuntoPrecio>, desde: Long, hasta: Long): List<Pair<Long, Double?>> {
        val porDia = puntos.groupBy { it.dia }
        // Los absurdos se quitan respecto a todo el periodo, no solo al día.
        val validos = limpiar(puntos.filter { it.dia in desde..hasta }).toSet()
        return (desde..hasta).map { d ->
            val v = porDia[d].orEmpty().distinctBy { it.clave }.map { it.valor }.filter { it in validos }
            d to (if (v.isEmpty()) null else mediana(v))
        }
    }

    /** Cambio en % de [antes] a [ahora]; null si no se puede calcular. */
    fun cambio(antes: Double?, ahora: Double?): Double? =
        if (antes == null || ahora == null || antes <= 0.0) null else (ahora - antes) / antes * 100.0

    /** Cambio despreciable (menos de 0,5 %): se muestra como «igual». */
    fun esIgual(cambio: Double): Boolean = abs(cambio) < 0.5
}
