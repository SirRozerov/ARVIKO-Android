package arviko.datos

/**
 * «Precio dudoso»: una oferta cuyo precio está muy por debajo de lo habitual para ese
 * producto. Decisión del proyecto (2 dic 2026).
 *
 * - Lo habitual es la MEDIANA de los anuncios distintos (mismo precio y cantidad cuentan una
 *   vez, para que un anuncio republicado 100 veces no arrastre la mediana).
 * - Se compara dentro del mismo producto y moneda; si hay cantidad, por precio unitario de
 *   la misma magnitud (kg, l, u); si no, por precio total.
 * - Dudoso = menos de 1/10 de la mediana. Con menos de [MINIMO_ANUNCIOS] anuncios distintos
 *   no se calcula nada.
 * - Nunca se borra ni se oculta: solo se marca.
 */
object PreciosDudosos {
    const val MINIMO_ANUNCIOS = 5
    const val FACTOR = 10.0

    fun calcular(filas: List<FilaPrecio>): Set<Long> {
        val dudosas = HashSet<Long>()
        val grupos = filas.groupBy { f ->
            val porUnidad = f.precioUnitario != null && f.unidadBase != null
            Triple(f.productoId, f.moneda, if (porUnidad) f.unidadBase else null)
        }
        for ((clave, lista) in grupos) {
            val porUnidad = clave.third != null
            fun valor(f: FilaPrecio): Double = if (porUnidad) f.precioUnitario!! else f.precioCentimos / 100.0
            val distintos = lista.distinctBy { Pair(it.precioCentimos, it.cantidadBase) }.map(::valor).sorted()
            if (distintos.size < MINIMO_ANUNCIOS) continue
            val mediana = if (distintos.size % 2 == 1) distintos[distintos.size / 2]
                else (distintos[distintos.size / 2 - 1] + distintos[distintos.size / 2]) / 2.0
            if (mediana <= 0.0) continue
            lista.filter { valor(it) < mediana / FACTOR }.forEach { dudosas += it.ofertaId }
        }
        return dudosas
    }
}
