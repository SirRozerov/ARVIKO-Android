package arviko.motor.busqueda

import arviko.motor.modelo.Moneda
import java.time.LocalDate

enum class Orden { PRECIO, PRECIO_DESC, PRECIO_UNITARIO, FECHA }

/**
 * Criterios explícitos de una búsqueda. Lo que resulta ambiguo va a [dudas] y
 * NO se aplica como filtro silencioso (regla heredada de `buscar.py`).
 */
data class Consulta(
    val texto: String = "",
    val producto: String? = null,
    /** Palabras libres cuando el producto no está en el léxico (búsqueda tolerante). */
    val terminos: List<String> = emptyList(),
    val categoria: String? = null,
    val moneda: Moneda? = null,
    val precioMin: Double? = null,
    val precioMax: Double? = null,
    val desde: LocalDate? = null,
    val hasta: LocalDate? = null,
    val excluir: List<String> = emptyList(),
    val orden: Orden = Orden.PRECIO,
    val limite: Int? = null,
    val incluirNoDisponibles: Boolean = false,
    /** Filtro «sin medicamentos». Por defecto se muestran, con su aviso. */
    val ocultarMedicamentos: Boolean = false,
    /** Mostrar también a quien COMPRA («compro USD a 930»). Por defecto solo ventas. */
    val incluirCompras: Boolean = false,
    val dudas: List<String> = emptyList(),
) {
    val tieneCriterio: Boolean
        get() = producto != null || categoria != null || terminos.isNotEmpty() || desde != null || hasta != null

    /**
     * Aplica un turno de refinamiento sobre la consulta anterior. Cada campo nuevo
     * sustituye al anterior; los que el turno no menciona se conservan. Corrige el
     * fallo de `Estado` en Python, que perdía `hasta` al continuar la conversación.
     */
    fun refinar(turno: Consulta): Consulta {
        val cambiaProducto = turno.producto != null && turno.producto != producto
        return Consulta(
            texto = turno.texto,
            producto = turno.producto ?: producto,
            terminos = if (turno.producto != null || turno.terminos.isNotEmpty()) turno.terminos else terminos,
            categoria = turno.categoria ?: if (cambiaProducto) null else categoria,
            moneda = turno.moneda ?: moneda,
            precioMin = turno.precioMin ?: if (cambiaProducto) null else precioMin,
            precioMax = turno.precioMax ?: if (cambiaProducto) null else precioMax,
            desde = turno.desde ?: desde,
            hasta = turno.hasta ?: hasta,
            excluir = (excluir + turno.excluir).distinct(),
            orden = if (turno.orden != Orden.PRECIO) turno.orden else orden,
            limite = turno.limite ?: limite,
            incluirNoDisponibles = turno.incluirNoDisponibles || incluirNoDisponibles,
            ocultarMedicamentos = turno.ocultarMedicamentos || ocultarMedicamentos,
            incluirCompras = turno.incluirCompras || incluirCompras,
            dudas = turno.dudas,
        )
    }
}
