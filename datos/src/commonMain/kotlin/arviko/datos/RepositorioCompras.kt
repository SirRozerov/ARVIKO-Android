package arviko.datos

import arviko.datos.entidades.AlertaEntidad
import arviko.datos.entidades.ElementoListaEntidad
import arviko.datos.entidades.OfertaOcultaEntidad
import java.time.Instant

/** Una alerta que se cumple con una oferta concreta. */
data class AvisoAlerta(val alerta: AlertaEntidad, val oferta: FilaOferta, val valor: Double)

/** Total de la lista de la compra por moneda (CUP, USD…), sin mezclar. */
data class TotalLista(val porMoneda: Map<String, Double>, val sinPrecio: Int)

/** Lista de la compra, alertas de precio y ofertas ocultas (0.10). Todo local. */
class RepositorioCompras(
    private val db: ArvikoDatabase,
    private val ahora: () -> Instant = { Instant.now() },
) {
    private val dao get() = db.dao()

    // --- Lista de la compra -----------------------------------------------------------
    suspend fun anadir(f: FilaOferta) = dao.insertarEnLista(ElementoListaEntidad(
        grupoId = f.grupoId, mensajeIdOrigen = f.mensajeIdOrigen, indice = f.indice, producto = f.producto,
        precioCentimos = f.precioCentimos, moneda = f.moneda, grupo = f.grupo, creadoEn = ahora().epochSecond))

    suspend fun lista() = dao.lista()
    /** Añade la oferta o, si ya estaba, la quita. Devuelve true si queda en la lista. */
    suspend fun alternar(f: FilaOferta): Boolean =
        if (dao.quitarDeListaPorOferta(f.grupoId, f.mensajeIdOrigen, f.indice) > 0) false else { anadir(f); true }
    suspend fun clavesEnLista() = dao.lista().map { Triple(it.grupoId, it.mensajeIdOrigen, it.indice) }.toSet()
    suspend fun marcar(id: Long, hecho: Boolean) = dao.marcarHecho(id, hecho)
    suspend fun unidades(id: Long, n: Int) = dao.fijarUnidades(id, n.coerceIn(1, 99))
    suspend fun quitar(id: Long) = dao.quitarDeLista(id)
    suspend fun quitarHechos() = dao.quitarHechos()

    /**
     * Lista inteligente: para cada producto de la lista, la oferta más barata de los últimos 7 días
     * (mismo producto, CUP, sin precios dudosos ni agotados). Se compara por precio por unidad de
     * peso/volumen cuando lo hay; si no, por precio. Solo sale si es más barata que la guardada.
     */
    suspend fun masBaratas(lista: List<ElementoListaEntidad>, hoyDia: Long = ahora().epochSecond / 86_400): Map<Long, FilaOferta> {
        val salida = mutableMapOf<Long, FilaOferta>()
        val actuales = mutableMapOf<String, List<FilaOferta>>()
        for (e in lista.filter { !it.hecho && it.precioCentimos != null }) {
            val filas = actuales.getOrPut(e.producto) {
                dao.buscarOfertas(null, e.producto, null, "CUP", null, null, hoyDia - 6, null, false, null, 500)
                    .filter { !it.precioDudoso && it.precioCentimos != null }
            }
            val propia = filas.firstOrNull { it.grupoId == e.grupoId && it.mensajeIdOrigen == e.mensajeIdOrigen && it.indice == e.indice }
            val mejor = if (propia?.precioUnitario != null) filas.filter { it.precioUnitario != null && it.unidadBase == propia.unidadBase }
                .minByOrNull { it.precioUnitario!! }?.takeIf { it.precioUnitario!! < propia.precioUnitario * 0.98 }
            else filas.minByOrNull { it.precioCentimos!! }?.takeIf { it.precioCentimos!! < e.precioCentimos!! * 0.98 && (e.moneda ?: "CUP") == "CUP" }
            if (mejor != null && !(mejor.grupoId == e.grupoId && mejor.mensajeIdOrigen == e.mensajeIdOrigen)) salida[e.id] = mejor
        }
        return salida
    }

    companion object {
        fun total(lista: List<ElementoListaEntidad>): TotalLista {
            val pendientes = lista.filter { !it.hecho }
            val conPrecio = pendientes.filter { it.precioCentimos != null }
            val porMoneda = conPrecio.groupBy { it.moneda ?: "?" }
                .mapValues { (_, l) -> l.sumOf { it.precioCentimos!! * it.unidades } / 100.0 }
            return TotalLista(porMoneda, pendientes.size - conPrecio.size)
        }

        /** Texto para compartir la lista (WhatsApp, SMS…), sin teléfonos ni enlaces. */
        fun textoLista(lista: List<ElementoListaEntidad>, formato: (Double) -> String): String = buildString {
            appendLine("Lista de la compra (ARVIKO)")
            lista.filter { !it.hecho }.forEach { e ->
                val precio = e.precioCentimos?.let { " · " + formato(it / 100.0) + " " + (e.moneda ?: "") } ?: ""
                appendLine("• " + (if (e.unidades > 1) "${e.unidades} × " else "") + e.producto + precio)
            }
            val t = total(lista)
            if (t.porMoneda.isNotEmpty()) append("Total estimado: " + t.porMoneda.entries.joinToString(" + ") { formato(it.value) + " " + it.key })
        }.trim()
    }

    // --- Alertas ----------------------------------------------------------------------
    suspend fun alertas() = dao.alertas()
    suspend fun crearAlerta(a: AlertaEntidad) = dao.insertarAlerta(a.copy(revisadaHasta = ahora().epochSecond - 3 * 86_400))
    suspend fun borrarAlerta(id: Long) = dao.borrarAlerta(id)

    /**
     * Comprueba las alertas con las ofertas publicadas desde la última revisión de cada una
     * (se llama al terminar una importación o un recálculo). Devuelve las que se cumplen.
     */
    suspend fun revisarAlertas(): List<AvisoAlerta> {
        val avisos = mutableListOf<AvisoAlerta>()
        for (a in dao.alertas()) {
            val desdeDia = a.revisadaHasta / 86_400
            val filas = dao.buscarOfertas(null, a.producto, null, null, null, null, desdeDia, null, false, null, 2_000,
                incluirCompras = true)
                .filter { it.tipo == a.tipo && (it.moneda == null || it.moneda == "CUP") && !it.precioDudoso }
                .filter { (it.fechaHoraUtc ?: (it.fechaDia ?: 0) * 86_400) > a.revisadaHasta }
            val candidatas = filas.mapNotNull { f ->
                val v = if (a.porUnidad) f.precioUnitario else f.precioCentimos?.div(100.0)
                v?.let { f to it }
            }.filter { (_, v) -> if (a.sentido == "BAJA") v < a.valor else v > a.valor }
            candidatas.minByOrNull { (_, v) -> if (a.sentido == "BAJA") v else -v }?.let { (f, v) -> avisos += AvisoAlerta(a, f, v) }
            dao.marcarAlertaRevisada(a.id, ahora().epochSecond)
        }
        return avisos
    }

    // --- Ocultas («Esto está mal») ------------------------------------------------------
    suspend fun ocultar(f: FilaOferta, motivo: String) = dao.ocultar(OfertaOcultaEntidad(f.grupoId, f.mensajeIdOrigen, f.indice,
        f.producto, f.precioCentimos, motivo, ahora().epochSecond))
    suspend fun ocultas() = dao.ocultas()
    suspend fun mostrar(o: OfertaOcultaEntidad) = dao.mostrar(o.grupoId, o.mensajeIdOrigen, o.indice)
}
