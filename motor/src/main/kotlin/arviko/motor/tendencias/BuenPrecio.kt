package arviko.motor.tendencias

/** ¿Es buen precio? Comparación de una oferta con los precios vistos (idea 1 de la 0.21). */
enum class NivelPrecio { BARATO, NORMAL, CARO }

data class Valoracion(val nivel: NivelPrecio, val mediana: Double, val minimo: Double, val maximo: Double, val anuncios: Int)

object BuenPrecio {
    /** Con menos anuncios distintos no se dice nada: con pocos datos la barra engañaría. */
    const val MINIMO_ANUNCIOS = 5

    /**
     * Sitúa [valor] entre los precios [vistos] (ya en la misma unidad; un precio por anuncio distinto).
     * Barato = por debajo del 85 % de la mediana; caro = por encima del 115 %. Quita antes los absurdos.
     */
    fun valorar(valor: Double, vistos: List<PuntoPrecio>): Valoracion? {
        if (valor <= 0) return null
        val limpios = Tasas.limpiar(vistos)
        if (limpios.size < MINIMO_ANUNCIOS) return null
        val m = Tasas.mediana(limpios)
        val nivel = when {
            valor < m * 0.85 -> NivelPrecio.BARATO
            valor > m * 1.15 -> NivelPrecio.CARO
            else -> NivelPrecio.NORMAL
        }
        return Valoracion(nivel, m, limpios.min(), limpios.max(), limpios.size)
    }
}
