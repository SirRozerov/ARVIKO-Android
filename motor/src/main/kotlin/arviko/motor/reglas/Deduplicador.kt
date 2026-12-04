package arviko.motor.reglas

import arviko.motor.modelo.Oferta
import arviko.motor.normalizacion.Corrector
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.max

/** Lo mínimo que necesita el deduplicador de cada oferta. */
data class OfertaIndexada(
    val id: Long,
    val grupo: String,
    val fecha: LocalDate?,
    val oferta: Oferta,
)

data class Cluster(val id: Long, val miembros: List<Long>, val motivos: List<String>)
data class PosibleDuplicado(val a: Long, val b: Long, val motivo: String)
data class AnalisisDuplicados(
    val clusters: List<Cluster>,
    val posibles: List<PosibleDuplicado>,
    val paresComparados: Int,
    val truncado: Boolean,
)

/**
 * Deduplicación en dos niveles (port de `dedupe.py`). No borra nada.
 *
 * - Duplicado confirmado: texto prácticamente igual sin contradicción de datos, o
 *   mismo producto + moneda + precio (±3 %) + cantidad + fecha cercana + apoyo textual.
 * - Posible duplicado: se informa sin agrupar.
 *
 * El parecido de texto usa Levenshtein normalizado en lugar de `difflib.SequenceMatcher`;
 * los umbrales son los de Python y deben recalibrarse con datos reales (ver docs).
 */
class Deduplicador(
    private val umbralTexto: Double = 0.75,
    private val umbralTextoFuerte: Double = 0.92,
    private val umbralTextoDebil: Double = 0.55,
    private val toleranciaPrecio: Double = 0.03,
    private val diasMaximos: Long = 3,
    private val maxParesPorProducto: Int = 2_000,
    private val maxParesTotal: Int = 20_000,
) {
    fun analizar(ofertas: List<OfertaIndexada>): AnalisisDuplicados {
        val padre = HashMap<Long, Long>().apply { ofertas.forEach { put(it.id, it.id) } }
        fun raiz(x: Long): Long {
            var r = x
            while (padre[r] != r) r = padre.getValue(r)
            return r
        }
        val motivos = HashMap<Long, MutableSet<String>>()
        val posibles = mutableListOf<PosibleDuplicado>()
        var pares = 0
        var truncado = false

        val porProducto = ofertas.filter { it.oferta.productoReconocido }.groupBy { it.oferta.producto }
        bucle@ for (lista in porProducto.values) {
            var paresProducto = 0
            for (i in lista.indices) for (j in i + 1 until lista.size) {
                if (pares >= maxParesTotal) { truncado = true; break@bucle }
                if (paresProducto >= maxParesPorProducto) { truncado = true; continue@bucle }
                pares++; paresProducto++
                val a = lista[i]; val b = lista[j]
                if (a.oferta.moneda != b.oferta.moneda) continue
                val (confirmado, posible) = clasificar(a, b, parecido(a.oferta.textoSegmento, b.oferta.textoSegmento))
                if (confirmado != null) {
                    val ra = raiz(a.id); val rb = raiz(b.id)
                    if (ra != rb) {
                        val nueva = minOf(ra, rb)
                        padre[maxOf(ra, rb)] = nueva
                        val acumulados = (motivos.remove(ra) ?: mutableSetOf()) + (motivos.remove(rb) ?: mutableSetOf())
                        motivos[nueva] = (acumulados + confirmado).toMutableSet()
                    } else motivos.getOrPut(ra) { mutableSetOf() } += confirmado
                } else if (posible != null) posibles += PosibleDuplicado(a.id, b.id, posible)
            }
        }
        val clusters = ofertas.groupBy { raiz(it.id) }.filter { it.value.size > 1 }
            .map { (r, miembros) -> Cluster(r, miembros.map { it.id }.sorted(), motivos[r].orEmpty().sorted()) }
            .sortedBy { it.id }
        return AnalisisDuplicados(clusters, posibles, pares, truncado)
    }

    private fun clasificar(a: OfertaIndexada, b: OfertaIndexada, ratio: Double): Pair<String?, String?> {
        val mismoGrupo = a.grupo == b.grupo
        val pa = a.oferta.precio?.valor; val pb = b.oferta.precio?.valor
        val precioConocido = pa != null && pb != null
        val mismoPrecio = precioConocido && abs(pa - pb) / max(pa, pb) <= toleranciaPrecio
        val ca = a.oferta.cantidad?.valorBase; val cb = b.oferta.cantidad?.valorBase
        val cantidadIgual = if (ca == null || cb == null) ca == null && cb == null
            else a.oferta.cantidad.unidadBase == b.oferta.cantidad.unidadBase && abs(ca - cb) <= max(0.01, 0.01 * max(ca, cb))
        val dias = if (a.fecha != null && b.fecha != null) abs(ChronoUnit.DAYS.between(a.fecha, b.fecha)) else null
        val fechaCerca = dias != null && dias <= diasMaximos
        val precioContradice = precioConocido && !mismoPrecio
        val fechaContradice = dias != null && !fechaCerca

        if (!precioContradice && !fechaContradice) {
            if (ratio >= umbralTextoFuerte) return "texto prácticamente idéntico" to null
            if (mismoGrupo && ratio >= umbralTexto) return "mismo grupo y texto casi idéntico" to null
        }
        val apoyoTextual = ratio >= (if (mismoGrupo) 0.35 else umbralTextoDebil)
        if (precioConocido && mismoPrecio && cantidadIgual && fechaCerca && apoyoTextual) {
            return "mismo producto, moneda, precio, cantidad y fecha cercana" to null
        }
        val posible = when {
            ratio >= umbralTextoFuerte && precioContradice -> "texto prácticamente idéntico, pero precio distinto"
            ratio >= umbralTextoFuerte && fechaContradice -> "texto prácticamente idéntico, pero $dias días de diferencia"
            mismoPrecio && cantidadIgual && fechaContradice -> "mismo precio y cantidad, pero $dias días de diferencia"
            mismoPrecio && cantidadIgual && dias == null -> "mismo precio y cantidad, sin fecha en alguna"
            mismoPrecio && cantidadIgual -> "mismo precio y cantidad, texto distinto"
            mismoGrupo && ratio >= umbralTextoDebil && ratio < umbralTexto -> "texto parecido, por debajo del umbral"
            else -> null
        }
        return null to posible
    }

    companion object {
        private const val MAX_TEXTO = 400

        /** Parecido 0..1 con filtros baratos (longitud y Jaccard) antes de Levenshtein. */
        fun parecido(textoA: String, textoB: String): Double {
            val a = textoA.replace('\n', ' ').take(MAX_TEXTO)
            val b = textoB.replace('\n', ' ').take(MAX_TEXTO)
            if (a.isEmpty() || b.isEmpty()) return 0.0
            val (corto, largo) = if (a.length <= b.length) a.length to b.length else b.length to a.length
            if (corto.toDouble() / largo < 0.35) return 0.0
            val pa = a.split(' ').toSet(); val pb = b.split(' ').toSet()
            val jaccard = (pa intersect pb).size.toDouble() / (pa union pb).size
            if (jaccard < 0.40) return 0.0
            val d = Corrector.damerauLevenshtein(a, b)
            return 1.0 - d.toDouble() / largo
        }
    }
}
