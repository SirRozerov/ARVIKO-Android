package arviko.datos

import arviko.motor.busqueda.Consulta
import arviko.motor.busqueda.InterpreteConsulta
import arviko.motor.busqueda.Orden
import java.time.LocalDate

/**
 * @param filas una fila por anuncio (la publicación más reciente de cada anuncio repetido).
 * @param vecesPublicado ofertaId -> cuántas veces se publicó ese mismo anuncio.
 */
data class ResultadoBusquedaDatos(
    val consulta: Consulta,
    val filas: List<FilaOferta>,
    val total: Int,
    val mensajes: List<String>,
    val vecesPublicado: Map<Long, Int> = emptyMap(),
)

/** Un grupo comparable: misma moneda y misma magnitud, ordenado por precio unitario. */
data class GrupoComparacion(val moneda: String, val unidadBase: String, val filas: List<FilaOferta>)
data class ComparacionDatos(val grupos: List<GrupoComparacion>, val noComparables: List<FilaOferta>)

/**
 * Consultas de lectura sobre la base. Las reglas son las del motor: nunca se mezclan
 * monedas ni magnitudes, lo ambiguo de la consulta no se convierte en filtro y lo
 * agotado se excluye salvo que se pida.
 */
class RepositorioOfertas(
    private val db: ArvikoDatabase,
    private val interprete: InterpreteConsulta = InterpreteConsulta(),
) {
    private val dao get() = db.dao()

    suspend fun buscar(texto: String, limite: Int = 50): ResultadoBusquedaDatos = buscar(interprete.interpretar(texto), limite)

    /**
     * @param grupoId solo ofertas de ese grupo.
     * @param soloDomicilio solo anuncios que dicen que hacen domicilio (gratis o no).
     */
    suspend fun buscar(c: Consulta, limite: Int = 50, grupoId: Long? = null, soloDomicilio: Boolean = false, ciudad: String? = null,
                       excluirGrupoId: Long? = null, ocultarDudosos: Boolean = false): ResultadoBusquedaDatos =
        // Filtrar y ordenar miles de filas fuera del hilo de la pantalla: la app no se traba en móviles sencillos.
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
        val gruposCiudad = ciudad?.let { cd -> dao.grupos().filter { it.ciudad == cd }.map { it.id }.toSet() }
        // «Esto está mal»: las ofertas ocultadas por el usuario no salen.
        val ocultas = dao.ocultas().map { Triple(it.grupoId, it.mensajeIdOrigen, it.indice) }.toSet()
        val mensajes = c.dudas.map { "pendiente de aclarar: $it" }.toMutableList()
        if (!c.tieneCriterio) {
            mensajes += "no se reconoció producto, categoría ni fecha en la consulta"
            return@withContext ResultadoBusquedaDatos(c, emptyList(), 0, mensajes)
        }
        val fts = c.terminos.takeIf { it.isNotEmpty() }?.joinToString(" ") { "${it.replace("\"", "")}*" }
        val filas = dao.buscarOfertas(
            base = c.producto,
            canonico = null,
            categoria = c.categoria,
            moneda = c.moneda?.name,
            minCentimos = c.precioMin?.let(Conversiones::aCentimos),
            maxCentimos = c.precioMax?.let(Conversiones::aCentimos),
            desdeDia = c.desde?.toEpochDay(),
            hastaDia = c.hasta?.toEpochDay(),
            incluirAgotados = c.incluirNoDisponibles,
            fts = fts,
            limite = 5_000,
            ocultarMedicamentos = c.ocultarMedicamentos,
            // En divisas lo que más se busca es quién COMPRA dólares (para cambiarlos por CUP):
            // se muestran las dos caras, cada una con su etiqueta.
            incluirCompras = c.incluirCompras || c.categoria == "divisas" || c.producto in DIVISAS_CANONICAS,
            // «pollo» encuentra también «muslo de pollo» y «pechuga de pollo» (3 dic 2026).
            amplio = true,
        ).filter { f -> c.excluir.none { Regex("\\b${Regex.escape(it)}\\b").containsMatchIn(f.producto) } }
            .filter { f -> grupoId == null || f.grupoId == grupoId }
            .filter { f -> gruposCiudad == null || f.grupoId in gruposCiudad }
            .filter { f -> excluirGrupoId == null || f.grupoId != excluirGrupoId }
            .filter { f -> !ocultarDudosos || !f.precioDudoso }
            .filter { f -> ocultas.isEmpty() || Triple(f.grupoId, f.mensajeIdOrigen, f.indice) !in ocultas }
            .filter { f -> !soloDomicilio || haceDomicilio(f) }
            .let { if (fts != null && c.producto == null) porLinea(it, c.terminos) else it }
        val (unicas, veces) = unaPorAnuncio(filas)
        // Dentro del orden elegido, la coincidencia exacta («pollo») va antes que las parecidas («muslo de pollo»).
        val exacto = c.producto
        val ordenadas = ordenar(unicas, c.orden).let { l ->
            if (exacto == null || c.orden != arviko.motor.busqueda.Orden.FECHA) l
            else l.sortedWith(compareByDescending<FilaOferta> { it.fechaDia ?: Long.MIN_VALUE }
                .thenBy { if (it.esCombo) 2 else if (it.base == exacto || it.producto == exacto) 0 else 1 }
                .thenByDescending { it.fechaHoraUtc ?: 0 })
        }
        if (ordenadas.isEmpty()) mensajes += "sin resultados para los criterios indicados"
        val lim = c.limite ?: limite
        return@withContext ResultadoBusquedaDatos(c, ordenadas.take(lim), ordenadas.size, mensajes, veces)
    }

    /**
     * Búsqueda por palabras sueltas («miel»): en un anuncio con muchos productos, la palabra está en
     * una línea concreta. Se quedan solo las ofertas de esa línea («crema peinadora… de miel 3000»),
     * no la primera del anuncio («culeros 210»). Si la palabra no está en ninguna línea de oferta
     * (p. ej. en el título), se deja como estaba. Prueba real de la 0.16 (3 dic 2026).
     */
    private suspend fun porLinea(filas: List<FilaOferta>, terminos: List<String>): List<FilaOferta> {
        if (terminos.isEmpty()) return filas
        val patrones = terminos.map { Regex("\\b" + Regex.escape(arviko.motor.normalizacion.Texto.normalizar(it).trim())) }
        val extractor = arviko.motor.extraccion.ExtractorOfertas()
        return filas.groupBy { it.grupoId to it.mensajeIdOrigen }.flatMap { (_, delAnuncio) ->
            if (delAnuncio.map { it.indice }.distinct().size < 2) return@flatMap delAnuncio
            val texto = textoDe(delAnuncio.first()) ?: return@flatMap delAnuncio
            val ofertas = extractor.extraer(arviko.motor.modelo.Publicacion("p", "g", null, texto)).ofertas
            val conPalabra = ofertas.indices.filter { i -> patrones.all { it.containsMatchIn(ofertas[i].textoSegmento) } }.toSet()
            delAnuncio.filter { it.indice in conPalabra }.ifEmpty { delAnuncio }
        }
    }

    /** El anuncio dice que lleva a domicilio («Sin domicilio» no cuenta). */
    fun haceDomicilio(f: FilaOferta): Boolean =
        arviko.motor.reglas.DetectorDetalles.decodificar(f.detalles).any { it.tipo == arviko.motor.reglas.TipoDetalle.DOMICILIO && it.texto != "Sin domicilio" }

    /** Texto del anuncio (sin teléfonos ni enlaces), o null si ya se borró por antigüedad. */
    suspend fun textoDe(f: FilaOferta): String? = if (f.textoPurgado) null else dao.textoDe(f.grupoId, f.mensajeIdOrigen)?.takeIf { it.isNotBlank() }

    /** Comparación de un producto exacto («arroz importado» no se compara con «arroz»). */
    suspend fun comparar(canonico: String, incluirAgotados: Boolean = false): ComparacionDatos = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
        val filas = unaPorAnuncio(dao.buscarOfertas(null, canonico, null, null, null, null, null, null, incluirAgotados, null, 5_000)).first
        val (comparables, no) = filas.partition { it.precioUnitario != null && it.moneda != null && it.unidadBase != null }
        val grupos = comparables.groupBy { it.moneda!! to it.unidadBase!! }
            .map { (k, v) -> GrupoComparacion(k.first, k.second, v.sortedBy { it.precioUnitario }) }
            .sortedWith(compareBy({ it.moneda != "CUP" }, { it.moneda }, { it.unidadBase }))
        ComparacionDatos(grupos, no)
    }

    /** Historial de precios de un producto exacto, del más antiguo al más reciente (incluye textos ya purgados). */
    suspend fun historial(canonico: String): List<FilaOferta> =
        dao.buscarOfertas(null, canonico, null, null, null, null, null, null, true, null, 50_000, incluirCompras = true)
            // Un anuncio republicado el mismo día cuenta una vez en el historial.
            .groupBy { Triple(it.huellaTexto, it.indice, it.fechaDia) }.values.map { g -> g.maxBy { it.fechaHoraUtc ?: 0 } }
            .sortedWith(compareBy(nullsFirst()) { it.fechaHoraUtc ?: it.fechaDia?.times(86_400) })

    private fun ordenar(l: List<FilaOferta>, orden: Orden): List<FilaOferta> {
        // Los precios dudosos van al final: se muestran, pero no encabezan «el más barato».
        // También al final: combos (precio de varios productos) y precios de una caja entera.
        val porMoneda = compareBy<FilaOferta>({ it.precioDudoso }, { it.esCombo || it.avisos.contains(arviko.motor.extraccion.ExtractorOfertas.AVISO_POR_CAJA) },
            { it.moneda == null }, { it.moneda != "CUP" }, { it.moneda })
        val c: Comparator<FilaOferta> = when (orden) {
            Orden.PRECIO -> porMoneda.thenBy(nullsLast()) { it.precioCentimos }
            Orden.PRECIO_DESC -> porMoneda.thenBy(nullsLast()) { it.precioCentimos?.let { p -> -p } }
            Orden.PRECIO_UNITARIO -> porMoneda.thenBy { it.unidadBase ?: "~" }.thenBy(nullsLast()) { it.precioUnitario }
            Orden.FECHA -> compareByDescending<FilaOferta, Long?>(nullsFirst()) { it.fechaHoraUtc ?: it.fechaDia?.times(86_400) }
        }
        return l.sortedWith(c)
    }

    companion object {
        /** Productos del léxico que son divisas. */
        val DIVISAS_CANONICAS = setOf("dolar (usd)", "euro", "mlc", "zelle")

        /** «Compra dólares» / «Vende dólares»: lo que hace quien publica el anuncio de una divisa. */
        fun accionDivisa(f: FilaOferta): String? {
            if (f.categoria != "divisas") return null
            val nombre = when (f.producto) { "dolar (usd)" -> "dólares"; "euro" -> "euros"; "mlc" -> "MLC"; "zelle" -> "Zelle"; else -> f.producto }
            return if (f.tipo == "COMPRA") "Compra $nombre" else "Vende $nombre"
        }
        fun dia(epochDay: Long?): LocalDate? = epochDay?.let(LocalDate::ofEpochDay)

        /**
         * Anuncios repetidos (mismo texto, o duplicado confirmado): se queda la publicación más
         * reciente. Decisión del proyecto (2 dic 2026). Devuelve las filas y cuántas veces se publicó cada una.
         */
        fun unaPorAnuncio(filas: List<FilaOferta>): Pair<List<FilaOferta>, Map<Long, Int>> {
            // Mismo grupo, producto, precio, moneda y cantidad = el mismo anuncio, aunque el vendedor
            // cambie otras líneas del texto (catálogos que se republican con retoques).
            val grupos = filas.groupBy { f ->
                f.clusterId?.let { "c$it#${f.producto}" }
                    ?: if (f.precioCentimos != null) "${f.grupoId}#${f.producto}#${f.precioCentimos}#${f.moneda}#${f.cantidadBase}#${f.tipo}"
                    else "${f.huellaTexto}#${f.indice}"
            }
            val veces = HashMap<Long, Int>()
            val unicas = grupos.values.map { g ->
                g.maxWith(compareBy<FilaOferta>({ it.fechaHoraUtc ?: it.fechaDia?.times(86_400) ?: 0 }, { it.ofertaId }))
                    .also { veces[it.ofertaId] = g.sumOf { f -> f.veces } }
            }
            return unicas to veces
        }

        /**
         * Enlace al mensaje original para el botón «Contactar». Solo existe para supergrupos
         * (los grupos básicos no tienen enlaces a mensajes). Formato por verificar con un
         * grupo real cuando se use TDLib o una exportación JSON con `id`.
         */
        fun enlaceTelegram(f: FilaOferta): String? {
            val chat = f.chatIdOrigen ?: return null
            if (f.tipoOrigen !in setOf("private_supergroup", "public_supergroup")) return null
            val interno = kotlin.math.abs(chat).toString().removePrefix("100").takeIf { chat < 0 } ?: chat.toString()
            return "https://t.me/c/$interno/${f.mensajeIdOrigen}"
        }
    }
}
