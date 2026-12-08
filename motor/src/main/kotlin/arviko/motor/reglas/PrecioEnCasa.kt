package arviko.motor.reglas

/**
 * Precio puesto en casa (idea 9 de la 0.21): precio + domicilio, solo cuando el anuncio dice claro
 * cuánto cuesta el domicilio en CUP («500 pesos el domicilio») o que es gratis. Si hay una condición
 * («a partir de 5 lb»), el total es aproximado. Ante la duda, null: no se inventa nada.
 */
data class PrecioCasa(val total: Double, val domicilio: Double, val aproximado: Boolean)

object PrecioEnCasa {
    private val COSTO = Regex("^Domicilio con costo \\((\\d{2,4})\\)$")

    fun calcular(precio: Double?, moneda: String?, detalles: List<Detalle>): PrecioCasa? {
        if (precio == null || precio <= 0 || (moneda != null && moneda != "CUP")) return null
        val d = detalles.firstOrNull { it.tipo == TipoDetalle.DOMICILIO } ?: return null
        val costo = when {
            d.texto == "Domicilio gratis" -> 0.0
            else -> COSTO.find(d.texto)?.groupValues?.get(1)?.toDoubleOrNull() ?: return null
        }
        return PrecioCasa(precio + costo, costo, aproximado = d.condicion != null)
    }
}
