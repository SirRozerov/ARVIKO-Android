package arviko.datos

import arviko.datos.entidades.OfertaEntidad
import arviko.motor.modelo.Cantidad
import arviko.motor.modelo.Confianza
import arviko.motor.modelo.Disponibilidad
import arviko.motor.modelo.Moneda
import arviko.motor.modelo.Oferta
import arviko.motor.modelo.Precio
import arviko.motor.modelo.Tramo
import arviko.motor.modelo.UnidadBase
import kotlin.math.roundToLong

/** Conversión entre el modelo del motor y las filas de Room. */
object Conversiones {
    /**
     * Equipos que nunca valen menos de unos miles de CUP. Sin moneda escrita y por debajo de
     * [TOPE_USD_SUPUESTO], el precio se toma como USD (marcado como supuesto). Prueba de calidad, 4 dic 2026.
     */
    val PRODUCTOS_CAROS = setOf("laptop", "telefono", "tablet", "televisor", "aire acondicionado", "refrigerador", "lavadora",
        "motorina", "monitor", "freidora de aire")
    const val TOPE_USD_SUPUESTO = 5_000.0

    /** 1425.5 -> 142550. El motor usa Double; la base, céntimos enteros. */
    fun aCentimos(valor: Double): Long = (valor * 100.0).roundToLong()
    fun deCentimos(c: Long): Double = c / 100.0

    fun unidad(abreviatura: String?): UnidadBase? = UnidadBase.entries.firstOrNull { it.abreviatura == abreviatura }

    fun aEntidad(o: Oferta, mensajeId: Long, indice: Int, productoId: Long, monedaPorDefecto: String? = null, detalles: String = ""): OfertaEntidad {
        // Divisas: la tasa siempre es en CUP, pero nadie lo escribe: también es un supuesto.
        val esDivisa = o.categoria == "divisas"
        // «Laptop 450»: ningún equipo caro cuesta 450 CUP; ese número son dólares (supuesto).
        val enDolares = o.precio != null && o.moneda == null && o.productoBase in PRODUCTOS_CAROS && o.precio!!.valor < TOPE_USD_SUPUESTO
        val suponer = o.precio != null && o.moneda == null && (monedaPorDefecto != null || enDolares)
        return aEntidadBase(o, mensajeId, indice, productoId).copy(
            moneda = if (enDolares) "USD" else if (suponer) monedaPorDefecto else o.moneda?.name,
            monedaSupuesta = suponer || (esDivisa && o.precio != null),
            detalles = detalles,
        )
    }

    private fun aEntidadBase(o: Oferta, mensajeId: Long, indice: Int, productoId: Long): OfertaEntidad = OfertaEntidad(
        mensajeId = mensajeId,
        indice = indice,
        productoId = productoId,
        reconocido = o.productoReconocido,
        precioCentimos = o.precio?.valor?.let(::aCentimos),
        moneda = o.moneda?.name,
        confianzaPrecio = o.precio?.confianza?.name,
        cantidadBase = o.cantidad?.valorBase,
        unidadBase = o.cantidad?.unidadBase?.abreviatura,
        cantidadOriginal = o.cantidad?.valorOriginal,
        unidadOriginal = o.cantidad?.unidadOriginal,
        precioUnitario = o.precioUnitario,
        disponibilidad = o.disponibilidad.name,
        vigenteHasta = o.vigenteHasta?.toEpochDay(),
        fechaAmbigua = o.fechaAmbigua,
        avisos = o.avisos.joinToString(" | "),
        esMedicamento = o.esMedicamento,
        medicamentoControlado = o.medicamentoControlado,
        tipo = o.tipo.name,
        descripcion = o.descripcion,
    )

    /** Oferta mínima para el deduplicador (que trabaja con el modelo del motor). */
    fun paraDuplicados(f: FilaParaDuplicados, texto: String): Oferta = Oferta(
        producto = f.producto,
        categoria = "",
        precio = f.precioCentimos?.let { Precio(deCentimos(it), f.moneda?.let(Moneda::valueOf), Confianza.ALTA, Tramo(0, 0)) },
        cantidad = f.cantidadBase?.let { c -> unidad(f.unidadBase)?.let { u -> Cantidad(c, u, c, u.abreviatura, Tramo(0, 0)) } },
        disponibilidad = Disponibilidad.NO_DECLARADA,
        productoReconocido = f.reconocido,
        avisos = emptyList(),
        textoSegmento = texto,
    )
}
