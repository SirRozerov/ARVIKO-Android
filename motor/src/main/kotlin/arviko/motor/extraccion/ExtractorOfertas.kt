package arviko.motor.extraccion

import arviko.motor.modelo.Cantidad
import arviko.motor.modelo.Confianza
import arviko.motor.modelo.Moneda
import arviko.motor.modelo.Precio
import arviko.motor.modelo.TipoAnuncio
import arviko.motor.modelo.Disponibilidad
import arviko.motor.modelo.UnidadBase
import arviko.motor.modelo.Extraccion
import arviko.motor.modelo.Oferta
import arviko.motor.modelo.Publicacion
import arviko.motor.normalizacion.Canonizador
import arviko.motor.normalizacion.ProductoDetectado
import arviko.motor.normalizacion.Texto

/**
 * Convierte una publicación en una o varias ofertas.
 *
 * Regla del proyecto (heredada de Buscador-Colón): si un dato no está en el texto,
 * queda en null y se avisa. Nunca se inventan precio, cantidad ni disponibilidad.
 *
 * Varios productos: cada línea (o viñeta) que nombra un producto abre un segmento; las
 * líneas sin producto se añaden al segmento anterior; si una sola línea nombra varios
 * productos y tiene varios números candidatos, se corta por el inicio de cada producto.
 */
class ExtractorOfertas(private val canonizador: Canonizador = Canonizador()) {

    /** @param sinIdentificar línea con precio propio cuyo producto no está en el léxico: es su propia oferta. */
    private data class Segmento(val texto: String, val producto: ProductoDetectado?, val esCombo: Boolean = false,
                                val sinIdentificar: Boolean = false)
    private data class Segmentacion(val segmentos: List<Segmento>, val cabecera: String)

    fun extraer(publicacion: Publicacion): Extraccion {
        val normalizado = Texto.normalizar(publicacion.texto)
        if (normalizado.isEmpty()) {
            return Extraccion(publicacion, emptyList(), listOf("publicación vacía"))
        }
        // «precious de los frijoles negros», «a como el X», «le queda Y?»: alguien pregunta, no vende (prueba de la 0.18).
        if (esPregunta(publicacion.texto, normalizado)) return Extraccion(publicacion, emptyList(), listOf("pregunta: no es una oferta"))
        // Mensajes de propaganda en inglés («tap below to binge…»): no son ofertas (datos reales, 5 dic 2026).
        if (esPropagandaEnIngles(normalizado)) return Extraccion(publicacion, emptyList(), listOf("propaganda: no es una oferta"))
        val avisos = mutableListOf<String>()
        val (segmentos, cabecera) = segmentar(normalizado)
        // Solo la cabecera («Todo disponible:») habla de todas las ofertas. Lo que diga
        // una línea concreta («aceite agotado») no se extiende a las demás.
        val disponibilidadGlobal = Disponibilidades.analizar(cabecera)

        val tipoPublicacion = tipoDe(normalizado.substringBefore('\n'), TipoAnuncio.VENTA)
        // Compraventa de divisas: solo si la publicación no nombra ningún otro producto.
        if (segmentos.none { it.producto != null }) {
            val divisas = arviko.motor.reglas.DetectorDivisas.buscar(normalizado)
            if (divisas.isNotEmpty()) {
                val ofertas = divisas.map { ofertaDivisa(it, normalizado, tipoDe(normalizado, tipoPublicacion), publicacion.fecha) }
                if (ofertas.size > 1) avisos += "publicación con ${ofertas.size} productos"
                return Extraccion(publicacion, ofertas, avisos)
            }
        }
        val ofertas = if (segmentos.none { it.producto != null || it.sinIdentificar }) {
            listOf(construir(Segmento(normalizado, null), disponibilidadGlobal.disponibilidad, publicacion.fecha, normalizado, tipoPublicacion))
        } else {
            segmentos.filter { it.producto != null || it.sinIdentificar }
                .map { construir(it, disponibilidadGlobal.disponibilidad, publicacion.fecha, normalizado, tipoPublicacion) }
        }
        // Una línea que habla del domicilio («domicilio incluido… de ser uno, $100 el fili») y se
        // queda sin precio al quitar lo que cuesta el domicilio no es una oferta (prueba real 0.12).
        val finales = sinMencionesSinPrecio(ofertas).filterNot { it.precio == null && LINEA_SERVICIO.containsMatchIn(it.textoSegmento) }
        if (finales.size > 1) avisos += "publicación con ${finales.size} productos"
        return Extraccion(publicacion, finales, avisos)
    }

    /**
     * En una lista con precios, una mención SIN precio que va ANTES de ofertas con precio del
     * mismo producto (o de una parte suya) es un título o una explicación: «Paquetes de pollo:»,
     * «los productos por libra (pollo y embutidos) se pesan en su casa». Saldría como «Precio no
     * indicado». Las líneas que dicen su disponibilidad («pollo 5 lb agotado») y las que van
     * después se conservan. Prueba real de la 0.6 (3 dic 2026).
     */
    private fun sinMencionesSinPrecio(ofertas: List<Oferta>): List<Oferta> {
        if (ofertas.none { it.precio != null } || ofertas.all { it.precio != null }) return ofertas
        return ofertas.filterIndexed { i, o ->
            if (o.precio != null) return@filterIndexed true
            if (Disponibilidades.analizar(o.textoSegmento).disponibilidad != Disponibilidad.NO_DECLARADA) return@filterIndexed true
            val esTitulo = ofertas.drop(i + 1).any { p ->
                p.precio != null && (p.productoBase == o.productoBase || p.productoBase.endsWith(" de ${o.productoBase}"))
            }
            !esTitulo
        }
    }

    /** Atajo para pruebas: extrae la primera oferta de un texto suelto. */
    fun extraerTexto(texto: String): Oferta? =
        extraer(Publicacion("tmp", "tmp", null, texto)).ofertas.firstOrNull()

    private fun segmentar(normalizado: String): Segmentacion {
        // (normalizado también da el contexto de farmacia de toda la publicación)
        val lineas = normalizado.split('\n').flatMap { it.split(';', '|') }.map { it.trim() }.filter { it.isNotEmpty() }
        val salida = mutableListOf<Segmento>()
        var cabecera = ""
        // Catálogo sin precios («se vende: nevera / espejo / lavadora / play station 2…»): cada línea es
        // un artículo distinto, aunque el léxico no lo conozca. Pegarlas a la anterior juntaba un
        // televisor con un play station (prueba real de la 0.18, 5 dic 2026).
        // Solo si ninguna línea tiene precio y nombra al menos dos productos distintos del léxico (una
        // ficha de un solo televisor con «nuevo en su caja», «con su control» no es un catálogo).
        val detectados = lineas.map { canonizador.detectarTodos(it) }
        val catalogo = lineas.size >= 5 && lineas.none { tienePrecio(it) } &&
            detectados.flatten().map { it.canonico }.distinct().size >= 2
        for ((n, linea) in lineas.withIndex()) {
            val productos = detectados[n]
            when {
                productos.isEmpty() && catalogo && esArticuloDeCatalogo(linea) ->
                    salida += Segmento(linea, null, sinIdentificar = true)
                // Una línea con nombre y precio propios es una oferta aunque el léxico no conozca el
                // producto («Mortadela 500 g 1800»). Pegarla a la anterior le cambiaría el precio.
                productos.isEmpty() && esLineaDeProductoDesconocido(linea) &&
                    (salida.isEmpty() || tienePrecio(salida.last().texto)) ->
                    salida += Segmento(linea, null, sinIdentificar = true)
                productos.isEmpty() && salida.isEmpty() -> cabecera = "$cabecera $linea".trim()
                productos.isEmpty() -> {
                    val ultimo = salida.removeAt(salida.lastIndex)
                    salida += ultimo.copy(texto = "${ultimo.texto} $linea")
                }
                else -> salida += partirLinea(linea, productos)
            }
        }
        if (salida.isEmpty()) return Segmentacion(listOf(Segmento(cabecera, null)), cabecera)
        if (cabecera.isNotEmpty() && salida.size == 1) {
            salida[0] = salida[0].copy(texto = "$cabecera ${salida[0].texto}")
        }
        return Segmentacion(salida, cabecera)
    }

    /** Si una línea tiene varios productos distintos y varios números, se corta por producto. */
    private fun partirLinea(linea: String, todosDetectados: List<ProductoDetectado>): List<Segmento> {
        val tokens = Texto.tokens(linea)
        val detectados = fusionarPartes(tokens, todosDetectados)
        // «celular Samsung» son dos formas del mismo producto; «con cargador» es un accesorio incluido.
        val productos = detectados
            .filterIndexed { i, p -> i == 0 || p.canonico != detectados[i - 1].canonico }
            .filterIndexed { i, p -> i == 0 || tokens.getOrNull(p.indiceToken - 1) !in ACOMPANANTES }
            // «traen 10 muslos», «caja de 30 huevos»: un número justo delante cuenta piezas del
            // producto anterior; no es otro producto (y ese número no es un precio).
            // Un número de 100 o más ya es un precio («arroz 1 lb 280, frijoles 1 lb 300»; prueba de la 0.18.1).
            .filterIndexed { i, p -> i == 0 || tokens.getOrNull(p.indiceToken - 1)?.let { t -> t.all(Char::isDigit) && t.length < 3 } != true }
        val unico = listOf(Segmento(linea, productos.first()))
        if (productos.distinctBy { it.canonico }.size < 2) return unico
        val inicios = productos.map { posicionToken(linea, tokens, it.indiceToken) }
        val partes = productos.indices.map { k ->
            val desde = if (k == 0) 0 else inicios[k]
            val hasta = if (k == productos.lastIndex) linea.length else inicios[k + 1]
            Segmento(linea.substring(desde, hasta).replace(FINAL_CONJUNCION, "").trim(' ', ','), productos[k])
        }
        // Se corta si cada parte tiene su propio precio o su propia disponibilidad
        // («arroz disponible, frijoles agotados»).
        val todasConPrecio = partes.all { p -> tienePrecio(p.texto) }
        val todasConDisponibilidad = partes.all { p ->
            Disponibilidades.analizar(p.texto).disponibilidad != Disponibilidad.NO_DECLARADA
        }
        if (todasConPrecio || todasConDisponibilidad) return partes
        // Varios productos y un único precio: es un combo. No se atribuye ese precio al
        // primer producto, porque contaminaría su comparación.
        if (tienePrecio(linea)) {
            val nombres = productos.map { it.canonico }.distinct()
            val nombreCombo = "combo (${nombres.joinToString(", ")})"
            val combo = ProductoDetectado(nombreCombo, "combo", productos.first().indiceToken, 0, esCombo = true)
            return listOf(Segmento(linea, combo, esCombo = true))
        }
        return unico
    }

    /**
     * «Pollo 10 lb de muslo», «jaba de pollo de 5 lb de muslos y contramuslos», «pollo… trae 10
     * muslos»: el producto genérico y su parte describen lo mismo; queda la parte («muslo de
     * pollo»). No se fusionan si entre los dos hay un precio («pollo 3000, pechuga de pollo 2500»).
     */
    private fun fusionarPartes(tokens: List<String>, detectados: List<ProductoDetectado>): List<ProductoDetectado> {
        if (detectados.size < 2) return detectados
        val quitar = detectados.filter { generico ->
            detectados.any { parte ->
                parte !== generico && parte.base.endsWith(" de ${generico.base}") && !hayPrecioEntre(tokens, generico, parte)
            }
        }.toSet()
        return if (quitar.isEmpty()) detectados else detectados.filter { it !in quitar }
    }

    /** Un número de 10 o más que no es cantidad («10 lb») ni cuenta piezas («10 muslos») separa dos ofertas. */
    private fun hayPrecioEntre(tokens: List<String>, a: ProductoDetectado, b: ProductoDetectado): Boolean {
        val (primero, segundo) = if (a.indiceToken < b.indiceToken) a to b else b to a
        for (k in (primero.indiceToken + primero.tokensUsados) until segundo.indiceToken) {
            val t = tokens[k]
            if (!t.all(Char::isDigit) || (t.toIntOrNull() ?: Int.MAX_VALUE) < 10) continue
            val siguiente = tokens.getOrNull(k + 1)
            if (siguiente in Cantidades.UNIDADES || k + 1 == segundo.indiceToken) continue
            // «de 10 a 12 muslos»: un rango de piezas.
            if (tokens.getOrNull(k - 1) in setOf("de", "entre") && tokens.getOrNull(k + 1) in setOf("a", "y")) continue
            if (tokens.getOrNull(k - 1) in setOf("a", "y") && tokens.getOrNull(k - 2)?.all(Char::isDigit) == true) continue
            return true
        }
        return false
    }

    /** Línea corta de un catálogo que nombra un artículo («cover para los telefonos», «puerta de madera»). */
    private fun esArticuloDeCatalogo(linea: String): Boolean {
        val tokens = Texto.tokens(linea)
        if (tokens.isEmpty() || tokens.size > 7 || tienePrecio(linea)) return false
        if (tokens.first() in ACOMPANANTES || TIPO_COMPRA.containsMatchIn(linea) || TIPO_VENTA.containsMatchIn(linea)) return false
        if (LINEA_SERVICIO.containsMatchIn(linea)) return false
        val palabras = tokens.filter { it.length >= 3 && it.none(Char::isDigit) && it !in RELLENO && it !in Cantidades.UNIDADES && it !in ESPECIFICACIONES }
        return palabras.isNotEmpty() && palabras.none { it in NO_SON_PRODUCTO }
    }

    /** Línea con al menos una palabra de producto y un precio de 10 o más. */
    private fun esLineaDeProductoDesconocido(linea: String): Boolean {
        val palabras = Texto.tokens(linea).filter { it.length >= 3 && it.none(Char::isDigit) && it !in RELLENO && it !in Cantidades.UNIDADES }
        if (palabras.isEmpty() || palabras.any { it in NO_SON_PRODUCTO }) return false
        if (TIPO_COMPRA.containsMatchIn(linea)) return false
        val precio = Precios.analizar(linea, Cantidades.buscar(linea).map { it.tramo }).precio ?: return false
        return precio.valor >= 10.0
    }

    private fun tipoDe(texto: String, porDefecto: TipoAnuncio): TipoAnuncio = when {
        TIPO_COMPRA.containsMatchIn(texto) && !TIPO_VENTA.containsMatchIn(texto) -> TipoAnuncio.COMPRA
        TIPO_VENTA.containsMatchIn(texto) -> TipoAnuncio.VENTA
        else -> porDefecto
    }

    private fun ofertaDivisa(t: arviko.motor.reglas.DetectorDivisas.Tasa, texto: String, tipo: TipoAnuncio, fecha: java.time.LocalDate?): Oferta {
        val avisos = mutableListOf(arviko.motor.reglas.DetectorDivisas.AVISO)
        if (t.tasa == null) avisos += "sin precio declarado"
        val precio = t.tasa?.let { Precio(it, Moneda.CUP, Confianza.MEDIA, arviko.motor.modelo.Tramo(t.inicio, t.fin)) }
        return Oferta(
            producto = t.nombre,
            categoria = "divisas",
            precio = precio,
            cantidad = Cantidad(1.0, UnidadBase.UNIDAD, 1.0, t.divisa.lowercase(), arviko.motor.modelo.Tramo(t.inicio, t.fin)),
            disponibilidad = Disponibilidad.NO_DECLARADA,
            productoReconocido = true,
            avisos = avisos,
            textoSegmento = texto,
            tipo = tipo,
        )
    }

    private fun tienePrecio(texto: String): Boolean =
        Precios.analizar(texto, Cantidades.buscar(texto).map { it.tramo }).precio != null

    private fun posicionToken(linea: String, tokens: List<String>, indice: Int): Int {
        var desde = 0
        for (i in 0..indice) {
            val p = linea.indexOf(tokens[i], desde)
            if (p < 0) return desde
            if (i == indice) return p
            desde = p + tokens[i].length
        }
        return desde
    }

    private fun construir(
        segmento: Segmento, disponibilidadGlobal: Disponibilidad, fechaPublicacion: java.time.LocalDate?, publicacion: String,
        tipoPublicacion: TipoAnuncio = TipoAnuncio.VENTA,
    ): Oferta {
        val avisos = mutableListOf<String>()
        val texto = segmento.texto
        val producto = segmento.producto
        // «telefono» a secas no distingue un Samsung A15 de un iPhone 13: se añade el modelo si se ve.
        val modelo = if (producto?.base == "telefono" && producto.variante == null) ModelosTelefono.de(texto) else null
        val nombre = modelo?.let { "telefono $it" } ?: producto?.canonico ?: nombreProvisional(texto)
        if (producto == null) avisos += "producto no reconocido en el léxico"

        if (segmento.esCombo) avisos += "un solo precio para varios productos (combo): no se compara por producto"
        val propia = Disponibilidades.analizar(texto)
        avisos += propia.avisos

        val cantidades = Cantidades.buscar(texto)
        // Las cantidades de una presentación agotada («vendido el de 5 kg») no son la de la oferta.
        val vigentes = cantidades.filter { c -> propia.tramosParciales.none { Cantidades.solapa(it, c.tramo) } }
        // «Huevos x 30»: «x N» sin unidad ni moneda, justo tras el nombre, puede ser un número
        // de piezas. Lo es si hay otro precio en el texto o si el producto se vende por piezas.
        val porPiezas = if (vigentes.isEmpty()) piezasTrasX(texto) ?: piezasTrae(texto) else null
        val analisisConPiezas = porPiezas?.let { Precios.analizar(texto, cantidades.map { c -> c.tramo } + it.tramo) }
        val usarPiezas = porPiezas != null && (analisisConPiezas?.precio != null || producto?.contable == true)
        val analisis = if (usarPiezas) analisisConPiezas!! else Precios.analizar(texto, cantidades.map { it.tramo })
        avisos += analisis.avisos
        // «10 lb a 855 la libra»: el precio por libra manda sobre el tamaño del paquete.
        val trasPrecio = analisis.precio?.let { precioPorUnidad(texto, it.tramo) }
        val cantidad = trasPrecio?.takeIf { it.unidadBase != UnidadBase.UNIDAD }
            ?: vigentes.firstOrNull() ?: (if (usarPiezas) porPiezas else null)
            ?: trasPrecio
            ?: analisis.precio?.let { porUnidadAntesDelPrecio(texto, it.tramo) }
            // «huevo suelto 130»: el precio es de una pieza (no se compara con el cartón de 30).
            ?: SUELTO.find(texto)?.let { m -> Cantidad(1.0, UnidadBase.UNIDAD, 1.0, "u", arviko.motor.modelo.Tramo(m.range.first, m.range.last + 1)) }
        if (cantidad == null) avisos += "sin cantidad declarada"
        cantidad?.nota?.let { avisos += it }
        if (analisis.precio != null && cantidad == null) avisos += "sin precio por unidad: falta la cantidad"
        // «Malta guajira caja 6000»: el único precio es el de la caja entera (no se mezcla con el de una).
        if (analisis.precio != null && cantidad == null && BULTO.containsMatchIn(texto) && !EN_SU_CAJA.containsMatchIn(texto))
            avisos += AVISO_POR_CAJA

        val disponibilidad = if (propia.disponibilidad == Disponibilidad.NO_DECLARADA) disponibilidadGlobal else propia.disponibilidad
        val vigencia = vigenciaDe(texto, fechaPublicacion)
        val detectado = arviko.motor.reglas.DetectorMedicamentos.analizar(texto, publicacion)
        // Un producto del léxico de la categoría «medicamentos» siempre lo es.
        val medicamento = if (producto?.categoria == "medicamentos") detectado.copy(
            esMedicamento = true,
            controlado = detectado.controlado || arviko.motor.reglas.DetectorMedicamentos.esControlado(producto.base),
        ) else detectado
        if (medicamento.esMedicamento) avisos += arviko.motor.reglas.DetectorMedicamentos.AVISO
        if (medicamento.controlado) avisos += arviko.motor.reglas.DetectorMedicamentos.AVISO_CONTROLADO

        return Oferta(
            producto = nombre,
            categoria = producto?.categoria ?: if (medicamento.esMedicamento) "medicamentos" else "otros",
            precio = analisis.precio,
            cantidad = cantidad,
            disponibilidad = disponibilidad,
            productoReconocido = producto != null,
            avisos = avisos.distinct(),
            textoSegmento = texto,
            productoBase = producto?.base ?: nombre,
            variante = modelo ?: producto?.variante,
            esCombo = producto?.esCombo == true,
            vigenteHasta = vigencia?.fecha,
            fechaAmbigua = vigencia?.ambigua == true,
            esMedicamento = medicamento.esMedicamento,
            medicamentoControlado = medicamento.controlado,
            tipo = tipoDe(texto, tipoPublicacion),
        )
    }

    /**
     * La misma oferta con la vigencia calculada para otra fecha de publicación: las
     * republicaciones de un texto comparten el análisis y solo cambia «hasta mañana».
     */
    fun conVigencia(o: Oferta, fecha: java.time.LocalDate?): Oferta {
        if (o.categoria == "divisas") return o
        val v = vigenciaDe(o.textoSegmento, fecha)
        val ambigua = v?.ambigua == true
        return if (v?.fecha == o.vigenteHasta && ambigua == o.fechaAmbigua) o else o.copy(vigenteHasta = v?.fecha, fechaAmbigua = ambigua)
    }

    /** «hasta el 5/12», «válido hasta mañana»: solo cuenta la fecha que sigue a «hasta». */
    private fun vigenciaDe(texto: String, referencia: java.time.LocalDate?): FechaDetectada? {
        if (referencia == null) return null
        for (m in HASTA.findAll(texto)) {
            val tramo = texto.substring(m.range.first, minOf(texto.length, m.range.first + 30))
            Fechas.buscar(tramo, referencia).firstOrNull { it.fecha != null }?.let { return it }
        }
        return null
    }

    /**
     * «500 cup la libra», «a 500 la libra», «500 cup/lb», «120 cup por libra», «90 cup c/u»:
     * el precio ya es por unidad, así que la cantidad es 1 de esa unidad.
     */
    private fun precioPorUnidad(texto: String, tramoPrecio: arviko.motor.modelo.Tramo): Cantidad? {
        val resto = texto.substring(tramoPrecio.fin)
        PRECIO_CADA_UNO.find(resto)?.let { m ->
            val t = arviko.motor.modelo.Tramo(tramoPrecio.fin + m.range.first, tramoPrecio.fin + m.range.last + 1)
            return Cantidad(1.0, UnidadBase.UNIDAD, 1.0, "u", t)
        }
        val m = PRECIO_POR_UNIDAD.find(resto) ?: return null
        val unidad = m.groupValues[1]
        val (factor, base) = Cantidades.UNIDADES[unidad] ?: return null
        val t = arviko.motor.modelo.Tramo(tramoPrecio.fin + m.range.first, tramoPrecio.fin + m.range.last + 1)
        return Cantidad(factor, base, 1.0, unidad, t)
    }

    /** «Muslos de pollo por libra $1000», «jamón x libra 1500»: la unidad va antes del precio. */
    private fun porUnidadAntesDelPrecio(texto: String, tramoPrecio: arviko.motor.modelo.Tramo): Cantidad? {
        val m = POR_UNIDAD_ANTES.findAll(texto.substring(0, tramoPrecio.inicio)).lastOrNull() ?: return null
        val unidad = m.groupValues[1].lowercase()
        val (factor, base) = Cantidades.UNIDADES[unidad] ?: return null
        return Cantidad(factor, base, 1.0, unidad, arviko.motor.modelo.Tramo(m.range.first, m.range.last + 1))
    }

    /** «traen 4 muslos», «trae 25 en (800)»: número de piezas del paquete. */
    private fun piezasTrae(texto: String): Cantidad? {
        val m = TRAE_PIEZAS.find(texto) ?: return null
        val n = m.groupValues[1].toDouble()
        if (n <= 0.0) return null
        val g = m.groups[1]!!.range
        return Cantidad(n, UnidadBase.UNIDAD, n, "u", arviko.motor.modelo.Tramo(g.first, g.last + 1))
    }

    /** «x 30» / «x30» que no va detrás de otra cantidad y no lleva moneda ni unidad. */
    private fun piezasTrasX(texto: String): Cantidad? {
        val m = POR_PIEZAS.find(texto) ?: return null
        val antes = texto.substring(0, m.range.first).trimEnd()
        // «5 lb x 2500»: tras una cantidad, «x N» es el precio.
        if (antes.isEmpty() || antes.last().isDigit() || antes.substringAfterLast(' ') in Cantidades.UNIDADES) return null
        val n = m.groupValues[1].toDouble()
        if (n <= 0.0) return null
        return Cantidad(n, UnidadBase.UNIDAD, n, "x", arviko.motor.modelo.Tramo(m.range.first, m.range.last + 1))
    }

    /** Pregunta corta sin ningún número que pueda ser precio. */
    private fun esPregunta(original: String, t: String): Boolean {
        if (t.length > 160 || CIFRAS.containsMatchIn(t)) return false
        if (INICIO_PREGUNTA.containsMatchIn(t)) return true
        // «¿Tienen aceite?»: una sola línea que acaba en «?» y no dice que vende.
        return original.trim().endsWith("?") && t.lines().size <= 2 && !TIPO_VENTA.containsMatchIn(t)
    }

    private fun esPropagandaEnIngles(t: String): Boolean {
        val tokens = Texto.tokens(t)
        if (tokens.size < 6) return false
        return tokens.count { it in INGLES } * 3 >= tokens.size
    }

    private fun nombreProvisional(texto: String): String =
        Texto.tokens(texto).filter {
            it !in RELLENO && it !in Cantidades.UNIDADES && it !in ESPECIFICACIONES && it.none(Char::isDigit) && it.length > 1
        }.take(3).joinToString(" ")

    companion object {
        private val CIFRAS = Regex("\\d{2}")
        private val INICIO_PREGUNTA = Regex("^\\W*(?:hola\\w*\\s+)?(?:precios? de|precious|a como|a cuanto|cuanto (?:cuesta|vale|esta|sale|cobran)|" +
            "les? queda|les? quedan|alguien (?:que )?(?:tiene|tenga|venda|vende|sabe)|quien (?:tiene|tenga|vende|venda)|" +
            "donde (?:hay|venden|puedo|consigo)|hay alguien|tienen\\b|tendran\\b)")
        private val INGLES = setOf("the", "is", "to", "here", "it", "get", "in", "below", "click", "tap", "link", "for", "you",
            "your", "this", "now", "today", "watch", "open", "access", "claim", "grab", "hit", "has", "out", "up", "all", "while",
            "quickly", "seconds", "without", "limits", "binge", "exposed", "posted", "uploaded", "unlocked", "arrived")
        private val TIPO_COMPRA = Regex("(?:^|\\n|[.!]\\s)\\s*(?:compro|compramos|busco|buscamos|necesito|necesitamos|se compra|se busca|compraria)\\b|^\\W*compro")
        private val TIPO_VENTA = Regex("\\b(?:vendo|vendemos|se vende|se venden|venta|ofertas?|oferton|disponibles?)\\b")
        private val LINEA_SERVICIO = Regex("^\\s*(?:servicio a |con |hago |hacemos |se hacen? )?(?:domicilios?|envios?|mensajeria|delivery|entregas?)\\b")
        /** Palabras de servicio que no nombran un producto («domicilio gratis por 50»). */
        private val NO_SON_PRODUCTO = setOf("domicilio", "domicilios", "envio", "envios", "mensajeria", "transferencia",
            "transferencias", "contacto", "llamar", "whatsapp", "pago", "billete", "billetes", "acepto", "aceptamos",
            // Direcciones: «Calle 5 #123 entre 2 y 4».
            "calle", "entre", "avenida", "esquina", "reparto", "edificio", "apto", "apartamento", "municipio", "km")
        private const val MONEDA_OPCIONAL = "(?:\\s*(?:cup|mn|pesos?|usd|dolares?|divisas?|mlc|eur|euros?|\\$|€))?"
        private val PRECIO_POR_UNIDAD = Regex(
            "^$MONEDA_OPCIONAL\\s*(?:/|la|el|por|cada)\\s*(kg|kilo|libra|lb|litro|lt|l|unidad|u|docena)(?![\\p{L}\\d])"
        )
        private val HASTA = Regex("\\bhasta\\b")
        /** Aviso de una oferta cuyo precio es el de una caja o un bulto sin decir cuántas trae. */
        const val AVISO_POR_CAJA = "precio por caja o bulto"
        private val BULTO = Regex("\\b(?:caja|cajas|jaba|jabas|fardo|fardos|paca|pacas|bulto|bultos)\\b")
        private val EN_SU_CAJA = Regex("\\b(?:en|con) su caja\\b")
        private val SUELTO = Regex("\\b(?:suelt[oa]s?|la unidad|por unidad|cada uno|cada una)\\b")
        private val POR_UNIDAD_ANTES = Regex("(?<![\\p{L}])(?:por|x|la|el|cada)\\s+(kg|kilo|libra|lb|litro)(?![\\p{L}\\d])", RegexOption.IGNORE_CASE)
        private val TRAE_PIEZAS = Regex(
            "(?<![\\p{L}])tra(?:e|en)\\s+(\\d{1,3})(?![\\d.,])" +
                "(?!\\s*(?:cup|mn|pesos?|usd|dolares?|mlc|\\$|${Cantidades.UNIDADES.keys.joinToString("|") { Regex.escape(it) }})(?![\\p{L}\\d]))",
            RegexOption.IGNORE_CASE,
        )
        private val POR_PIEZAS = Regex(
            "(?<![\\p{L}\\d])x\\s*(\\d{1,3})(?![\\d.,])(?!\\s*(?:k|mil)(?![\\p{L}]))" +
                "(?!\\s*(?:cup|mn|pesos?|usd|dolares?|divisas?|mlc|eur|euros?|\\$|€)(?![\\p{L}]))" +
                "(?!\\s*(?:${Cantidades.UNIDADES.keys.joinToString("|") { Regex.escape(it) }})(?![\\p{L}\\d]))"
        )
        private val PRECIO_CADA_UNO = Regex("^$MONEDA_OPCIONAL\\s*(?:c/u|cada una?|la unidad|por unidad|xu|x u)(?![\\p{L}])")
        private val ESPECIFICACIONES = setOf("gb", "tb", "mb", "mah", "w", "v", "hp", "mp", "pulgadas", "pulg", "btu",
            "tonelada", "toneladas", "cm", "mm", "mts", "metros", "amp", "amperes", "ram", "ssd").minus(setOf("ram", "ssd"))

        /** Palabras que convierten el producto siguiente en accesorio del anterior. */
        private val ACOMPANANTES = setOf("con", "incluye", "incluido", "mas", "trae")

        private val FINAL_CONJUNCION = Regex("[\\s,]+(?:y|e|o)\\s*$")

        val RELLENO = setOf(
            "vendo", "venta", "se", "vende", "oferta", "ofertas", "oferton", "barato", "buen", "precio", "precios",
            "disponible", "disponibles", "hay", "tengo", "tiene", "quedan", "ultimas", "ultima", "nuevo", "nueva",
            "nuevos", "interesados", "escribir", "privado", "pv", "mp", "dm", "al", "por", "para", "con", "de", "del",
            "la", "el", "los", "las", "un", "una", "y", "en", "info", "informacion", "whatsapp", "telegram", "grupo",
            "cup", "usd", "mlc", "mn", "a", "x", "$",
        )
    }
}
