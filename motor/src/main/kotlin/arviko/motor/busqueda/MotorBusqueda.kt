package arviko.motor.busqueda

import arviko.motor.extraccion.ExtractorOfertas
import arviko.motor.modelo.Disponibilidad
import arviko.motor.modelo.Moneda
import arviko.motor.modelo.Publicacion
import arviko.motor.normalizacion.Corrector
import arviko.motor.normalizacion.Texto
import arviko.motor.reglas.OfertaFechada

data class ResultadoBusqueda(
    val consulta: Consulta,
    /** Coincidencias del producto pedido (o sus variedades), ya ordenadas y limitadas. */
    val ofertas: List<OfertaFechada>,
    /** Total antes de aplicar el límite. */
    val total: Int,
    /** Productos que contienen lo buscado pero son otros («pechuga de pollo» al pedir «pollo»). */
    val relacionados: List<OfertaFechada>,
    val mensajes: List<String>,
)

/**
 * Motor de búsqueda en memoria. Es la referencia funcional de lo que después hará
 * Room + FTS4/FTS5 en Android: mismas reglas, mismos resultados esperados.
 */
class MotorBusqueda(
    private val extractor: ExtractorOfertas = ExtractorOfertas(),
    private val interprete: InterpreteConsulta = InterpreteConsulta(),
) {
    private val entradas = mutableListOf<OfertaFechada>()
    /** Índice invertido: token normalizado -> posiciones en [entradas]. */
    private val indice = HashMap<String, MutableSet<Int>>()

    val tamano: Int get() = entradas.size

    fun indexar(publicacion: Publicacion) {
        val extraccion = extractor.extraer(publicacion)
        for (oferta in extraccion.ofertas) {
            val pos = entradas.size
            entradas += OfertaFechada(oferta, publicacion.grupo, publicacion.id, publicacion.fecha)
            (Texto.tokens(oferta.textoSegmento) + oferta.producto.split(' ')).forEach { token ->
                indice.getOrPut(token) { mutableSetOf() } += pos
            }
        }
    }

    /** Retira todas las ofertas de una publicación (mensaje borrado en el grupo). */
    fun retirar(referencia: String) {
        val conservar = entradas.filter { it.referencia != referencia }
        entradas.clear(); indice.clear()
        conservar.forEach { e ->
            val pos = entradas.size
            entradas += e
            (Texto.tokens(e.oferta.textoSegmento) + e.oferta.producto.split(' ')).forEach { indice.getOrPut(it) { mutableSetOf() } += pos }
        }
    }

    fun buscar(texto: String): ResultadoBusqueda = ejecutar(interprete.interpretar(texto))

    fun ejecutar(consulta: Consulta): ResultadoBusqueda {
        val mensajes = consulta.dudas.map { "pendiente de aclarar: $it" }.toMutableList()
        if (!consulta.tieneCriterio) {
            mensajes += "no se reconoció producto, categoría ni fecha en la consulta"
            return ResultadoBusqueda(consulta, emptyList(), 0, emptyList(), mensajes)
        }
        val candidatos = candidatosPorTerminos(consulta)
        val filtradas = candidatos.map { entradas[it] }.filter { pasaFiltros(it, consulta) }
        val (principales, relacionados) = filtradas.partition { coincideProducto(it, consulta) == Coincidencia.EXACTA }
        val relacionadosReales = relacionados.filter { coincideProducto(it, consulta) == Coincidencia.RELACIONADA }
        val ordenadas = ordenar(unaPorAnuncio(principales), consulta.orden)
        if (ordenadas.isEmpty()) mensajes += "sin resultados para los criterios indicados"
        return ResultadoBusqueda(
            consulta = consulta,
            ofertas = consulta.limite?.let { ordenadas.take(it) } ?: ordenadas,
            total = ordenadas.size,
            relacionados = ordenar(relacionadosReales, consulta.orden),
            mensajes = mensajes,
        )
    }

    /**
     * Anuncios repetidos (mismo texto, producto y precio): se muestra solo la publicación
     * más reciente. Decisión del proyecto (2 dic 2026).
     */
    private fun unaPorAnuncio(l: List<OfertaFechada>): List<OfertaFechada> =
        l.groupBy { e ->
            if (e.oferta.precio != null) listOf(e.grupo, e.oferta.producto, e.oferta.precio.valor, e.oferta.moneda, e.oferta.cantidad?.valorBase)
            else listOf(e.oferta.producto, e.oferta.textoSegmento)
        }
            .values.map { grupo -> grupo.maxWith(compareBy(nullsFirst()) { it.fecha }) }

    private enum class Coincidencia { EXACTA, RELACIONADA, NINGUNA }

    private fun coincideProducto(e: OfertaFechada, c: Consulta): Coincidencia {
        val p = c.producto ?: return Coincidencia.EXACTA
        val actual = e.oferta.producto
        return when {
            actual == p || actual.startsWith("$p ") -> Coincidencia.EXACTA
            Regex("\\b${Regex.escape(p)}\\b").containsMatchIn(actual) -> Coincidencia.RELACIONADA
            else -> Coincidencia.NINGUNA
        }
    }

    /** Usa el índice invertido para no recorrer todo cuando hay términos libres. */
    private fun candidatosPorTerminos(c: Consulta): Set<Int> {
        if (c.terminos.isEmpty()) return entradas.indices.toSet()
        var resultado: Set<Int>? = null
        for (termino in c.terminos) {
            val umbral = Corrector.umbralPara(termino.length)
            val posiciones = indice.filterKeys { k ->
                k == termino || (umbral > 0 && kotlin.math.abs(k.length - termino.length) <= umbral &&
                    Corrector.damerauLevenshtein(k, termino, umbral) <= umbral)
            }.values.flatten().toSet()
            resultado = resultado?.intersect(posiciones) ?: posiciones
        }
        return resultado.orEmpty()
    }

    private fun pasaFiltros(e: OfertaFechada, c: Consulta): Boolean {
        val o = e.oferta
        if (c.producto != null && coincideProducto(e, c) == Coincidencia.NINGUNA) return false
        // «medicamentos» abarca todo lo marcado por el detector, aunque el léxico le dé otra categoría.
        if (c.categoria == "medicamentos") { if (!o.esMedicamento) return false }
        else if (c.categoria != null && o.categoria != c.categoria) return false
        if (c.moneda != null && o.moneda != c.moneda) return false
        if (c.precioMin != null || c.precioMax != null) {
            val v = o.precio?.valor ?: return false
            if (c.precioMin != null && v < c.precioMin) return false
            if (c.precioMax != null && v > c.precioMax) return false
        }
        if (c.desde != null && (e.fecha == null || e.fecha.isBefore(c.desde))) return false
        if (c.hasta != null && (e.fecha == null || e.fecha.isAfter(c.hasta))) return false
        if (c.excluir.isNotEmpty()) {
            val texto = "${o.producto} ${o.textoSegmento}"
            if (c.excluir.any { Regex("\\b${Regex.escape(it)}\\b").containsMatchIn(texto) }) return false
        }
        if (!c.incluirNoDisponibles && o.disponibilidad == Disponibilidad.NO_DISPONIBLE) return false
        if (c.ocultarMedicamentos && o.esMedicamento) return false
        if (!c.incluirCompras && o.tipo == arviko.motor.modelo.TipoAnuncio.COMPRA) return false
        return true
    }

    private fun ordenar(lista: List<OfertaFechada>, orden: Orden): List<OfertaFechada> {
        val porMoneda = compareBy<OfertaFechada>({ it.oferta.moneda == null }, { it.oferta.moneda != Moneda.CUP }, { it.oferta.moneda?.name })
        val criterio: Comparator<OfertaFechada> = when (orden) {
            Orden.PRECIO -> porMoneda.thenBy(nullsLast()) { it.oferta.precio?.valor }
            Orden.PRECIO_DESC -> porMoneda.thenBy(nullsLast()) { it.oferta.precio?.valor?.let { v -> -v } }
            Orden.PRECIO_UNITARIO -> porMoneda.thenBy { it.oferta.cantidad?.unidadBase?.name ?: "~" }
                .thenBy(nullsLast()) { it.oferta.precioUnitario }
            Orden.FECHA -> compareByDescending<OfertaFechada, java.time.LocalDate?>(nullsFirst()) { it.fecha }
        }
        return lista.sortedWith(criterio)
    }
}
