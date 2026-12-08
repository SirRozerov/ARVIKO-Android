package arviko.motor.modelo

import java.time.LocalDate

/** Monedas que circulan en los grupos. `null` en un campo de moneda significa «no declarada». */
enum class Moneda(val simbolo: String) {
    CUP("CUP"), USD("USD"), MLC("MLC"), EUR("EUR");
}

/** Magnitud física a la que se normaliza una cantidad. */
enum class UnidadBase(val abreviatura: String) {
    KILOGRAMO("kg"), LITRO("l"), UNIDAD("u");
}

/** Lo que dice la publicación sobre la existencia del producto. Nunca se infiere «disponible». */
enum class Disponibilidad { DISPONIBLE, NO_DISPONIBLE, RESERVADO, NO_DECLARADA }

/** Quien publica vende (oferta) o busca comprar (demanda). Por defecto se muestran solo las ventas. */
enum class TipoAnuncio { VENTA, COMPRA }

/** Grado de confianza de un dato extraído. */
enum class Confianza { ALTA, MEDIA, BAJA }

/** Tramo del texto normalizado del que salió un dato (para depurar y explicar). */
data class Tramo(val inicio: Int, val fin: Int)

data class Precio(
    val valor: Double,
    val moneda: Moneda?,
    val confianza: Confianza,
    val tramo: Tramo,
)

data class Cantidad(
    /** Valor ya convertido a la unidad base (5 lb -> 2.268 kg). */
    val valorBase: Double,
    val unidadBase: UnidadBase,
    /** Valor y unidad tal como venían escritos. */
    val valorOriginal: Double,
    val unidadOriginal: String,
    val tramo: Tramo,
    /** Observación sobre cómo se leyó (p. ej. separador ambiguo). */
    val nota: String? = null,
)

/** Una oferta extraída de (una parte de) una publicación. */
data class Oferta(
    val producto: String,
    val categoria: String,
    val precio: Precio?,
    val cantidad: Cantidad?,
    val disponibilidad: Disponibilidad,
    val productoReconocido: Boolean,
    val avisos: List<String>,
    /** Texto normalizado del segmento que originó la oferta. */
    val textoSegmento: String,
    /** Producto sin variante: «arroz» para «arroz importado». */
    val productoBase: String = producto,
    val variante: String? = null,
    /** Un único precio para varios productos. */
    val esCombo: Boolean = false,
    /** «Hasta el 5/12»: último día en que la oferta dice ser válida, si se indica. */
    val vigenteHasta: java.time.LocalDate? = null,
    /** La fecha de vigencia se dedujo con dudas (solo día, mm/dd…). */
    val fechaAmbigua: Boolean = false,
    /** Medicamento detectado por reglas: la app permite ocultarlo y muestra un aviso. */
    val esMedicamento: Boolean = false,
    /** Medicamento controlado (benzodiacepinas, opioides…). Implica [esMedicamento]. */
    val medicamentoControlado: Boolean = false,
    val tipo: TipoAnuncio = TipoAnuncio.VENTA,
    /** Tipo, marca u origen que el anuncio pone tras el nombre («guyanes» en «arroz guyanes»). Solo para mostrar. */
    val descripcion: String? = null,
) {
    /**
     * Precio por unidad base; solo existe si hay precio y cantidad. Se redondea a 4
     * decimales para que el mismo dato dé siempre el mismo valor (90 / 0,3 = 300, no
     * 300,00000000000006) y las comparaciones y la base de datos sean estables.
     */
    val precioUnitario: Double?
        get() {
            val p = precio ?: return null
            val c = cantidad ?: return null
            if (c.valorBase <= 0.0) return null
            return Math.round(p.valor / c.valorBase * 10_000.0) / 10_000.0
        }

    val moneda: Moneda? get() = precio?.moneda
}

/** Publicación de origen (en el futuro vendrá de TDLib; hoy, de pruebas o importaciones). */
data class Publicacion(
    val id: String,
    val grupo: String,
    val fecha: LocalDate?,
    val texto: String,
)

/** Resultado de procesar una publicación completa. */
data class Extraccion(
    val publicacion: Publicacion,
    val ofertas: List<Oferta>,
    val avisos: List<String>,
) {
    val esMultiproducto: Boolean get() = ofertas.size > 1
}
