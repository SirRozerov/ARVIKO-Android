package arviko.motor.tendencias

/**
 * Qué tiene gráfica y «% frente a la semana anterior» en Tendencias: las divisas y los productos
 * cuyo precio no depende de la marca ni de la calidad (pollo, huevos, arroz, aceite, café…).
 * Zapatillas, ropa, teléfonos o laptops mezclan marcas y calidades: su «cambio» engaña
 * (p. ej. −66,7 % solo porque esta semana se anunciaron otras zapatillas). Decisión del proyecto (3 dic 2026).
 * Para ampliar: añadir la categoría del léxico aquí, o quitar un producto con [EXCLUIDOS].
 */
object Comparables {
    val CATEGORIAS = listOf("alimentos", "bebidas", "energia")
    /** Productos de esas categorías que aun así varían por marca o calidad. */
    val EXCLUIDOS = emptySet<String>()
    /** Anuncios distintos que necesita una semana para calcular su precio típico. */
    const val MINIMO_ANUNCIOS_SEMANA = 5

    fun esComparable(categoria: String?, canonico: String) =
        (categoria == "divisas" || categoria in CATEGORIAS) && canonico !in EXCLUIDOS
}
