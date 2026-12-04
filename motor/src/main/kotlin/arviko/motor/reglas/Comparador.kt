package arviko.motor.reglas

import arviko.motor.modelo.Moneda
import arviko.motor.modelo.Oferta
import arviko.motor.modelo.UnidadBase

/** Oferta acompañada de su procedencia, para comparar y mostrar. */
data class OfertaFechada(val oferta: Oferta, val grupo: String, val referencia: String, val fecha: java.time.LocalDate?)

data class GrupoComparable(
    val moneda: Moneda,
    val unidadBase: UnidadBase,
    /** Ordenadas de menor a mayor precio unitario. */
    val ofertas: List<OfertaFechada>,
) {
    val mejor: OfertaFechada get() = ofertas.first()
}

data class Comparacion(
    val grupos: List<GrupoComparable>,
    /** Ofertas sin precio, sin moneda o sin cantidad: se muestran aparte, nunca se ordenan con las otras. */
    val noComparables: List<Pair<OfertaFechada, String>>,
)

/**
 * Comparación de ofertas. Reglas (heredadas y endurecidas):
 * - Nunca se comparan monedas distintas (CUP con USD o MLC).
 * - Nunca se comparan magnitudes distintas (precio por kg con precio por litro).
 * - Una oferta sin moneda declarada no es comparable aunque tenga precio.
 */
object Comparador {
    fun comparar(ofertas: List<OfertaFechada>): Comparacion {
        val noComparables = mutableListOf<Pair<OfertaFechada, String>>()
        val comparables = mutableListOf<OfertaFechada>()
        for (o in ofertas) {
            val motivo = when {
                o.oferta.precio == null -> "sin precio"
                o.oferta.moneda == null -> "sin moneda declarada"
                o.oferta.cantidad == null -> "sin cantidad: no hay precio por unidad"
                else -> null
            }
            if (motivo == null) comparables += o else noComparables += o to motivo
        }
        val grupos = comparables
            .groupBy { it.oferta.moneda!! to it.oferta.cantidad!!.unidadBase }
            .map { (clave, lista) -> GrupoComparable(clave.first, clave.second, lista.sortedBy { it.oferta.precioUnitario }) }
            .sortedWith(compareBy({ it.moneda != Moneda.CUP }, { it.moneda.name }, { it.unidadBase.name }))
        return Comparacion(grupos, noComparables)
    }
}
