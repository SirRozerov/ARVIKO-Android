package arviko.motor.reglas

/** Tipo de detalle del anuncio; el orden es el de las etiquetas en la tarjeta. */
enum class TipoDetalle { PRESENTACION, DOMICILIO, PAGO, ESTADO, GARANTIA, BILLETES, ZONA }

/** Un dato útil para quien compra, ya redactado para mostrar («Domicilio gratis»). */
data class Detalle(val tipo: TipoDetalle, val texto: String, val condicion: String? = null) {
    /** Para el detalle del anuncio: «Domicilio gratis a partir de 5 lb de arroz». En la tarjeta va solo [texto]. */
    val completo: String get() = if (condicion == null) texto else (if (texto == "Hace domicilio") "Domicilio" else texto) + " " + condicion
}

/**
 * Detalles del anuncio que ayudan a decidir: domicilio, forma de pago, nuevo o usado,
 * garantía, billetes que no se aceptan y zona de entrega. Trabaja sobre el texto ya
 * normalizado (minúsculas, sin tildes, sin teléfonos). Solo afirma lo que el texto dice de
 * forma clara: ante la duda, no pone nada. Decisión del proyecto (3 dic 2026).
 */
object DetectorDetalles {
    private val DOMICILIO = Regex("\\b(?:domicilios?|mensajeria|(?<!power )delivery|envios? a domicilio|te lo llevamos|se lo llevamos|llevamos a (?:su|tu) casa)\\b")
    private val SIN_DOMICILIO = Regex("\\b(?:sin domicilio|no (?:hay|hacemos|hago|tenemos) domicilios?|no se hacen? domicilios?|solo recogida|recogida en (?:el )?local)\\b")
    private val GRATIS = Regex("\\b(?:domicilios?|mensajeria|delivery|envios?)\\s+(?:es\\s+|totalmente\\s+|completamente\\s+)?(?:gratis|gratuitos?|free|incluidos?)\\b|\\b(?:gratis|gratuito)\\s+(?:el\\s+)?(?:domicilio|envio|mensajeria)\\b")
    /**
     * Condición del domicilio («a partir de 5 libras de arroz», «por compras de 3000», «por más de un
     * producto»): va en el detalle del anuncio, no en la tarjeta. Tiene que llevar una cantidad.
     */
    private val CONDICION = Regex("\\b(?:domicilios?|mensajeria|envios?|delivery)\\b[^\\n]{0,40}?\\b((?:a partir de|desde|por compras? (?:de|mayores? de|superiores? a)|comprando|minimo(?: de)?|por mas de|en compras de|de (?=\\d+ en adelante))\\s*[^\\n.;,!()]{1,40})")
    private val CON_CANTIDAD = Regex("\\d|\\b(?:un|una|dos|tres|cuatro|cinco|seis|siete|ocho|nueve|diez)\\b")
    private val CON_COSTO = Regex("\\b(?:domicilios?|mensajeria|envios?)\\b[^\\n]{0,40}?\\b(?:costo adicional|con costo|se cobra|precio adicional|tiene costo|(\\d{2,4})\\s*(?:pesos|cup|mn)\\s+(?:el|de)\\s+domicilio)\\b" +
        "|\\b(\\d{2,4})\\s*(?:pesos|cup|mn)?\\s+(?:el|de)\\s+domicilio\\b")
    private val ZONA = Regex("\\b(?:domicilios?|mensajeria|envios?)\\b[^\\n]{0,40}?\\b(?:dentro de|en todo|por todo)\\s+(?:el\\s+|la\\s+)?([a-zñ]{4,20})\\b")
    private val ZONAS_NO = setOf("ciudad", "pueblo", "municipio", "reparto", "zona", "provincia", "casa", "horario")

    /** «transferencia» y sus faltas frecuentes («tranferencia», «trasferencia»). */
    private const val TRANSF = "tra(?:n?s|n)ferencias?"
    private val NO_TRANSFERENCIA = Regex("\\bno\\s+(?:se\\s+)?(?:acepta(?:mos|n)?|aceptamos|hay|trabajamos con|hacemos)\\s+(?:pagos?\\s+(?:por|con)\\s+)?$TRANSF\\b|\\bsin $TRANSF\\b|\\bsolo (?:en )?efectivo\\b")
    private val SOLO_TRANSFERENCIA = Regex("\\bsolo (?:por |con |en )?$TRANSF\\b|\\bno (?:se acepta |aceptamos |acepto )?efectivo\\b")
    private val TRANSFERENCIA = Regex("\\b(?:$TRANSF|transfermovil|enzona|pago movil)\\b")
    /** «pagan desde allá», «pago desde el exterior»: cobro a familiares fuera de Cuba. */
    private val DESDE_FUERA = Regex("\\b(?:pag(?:an|a|o|ar)|pagos?)\\s+desde\\s+(?:alla|afuera|fuera|el exterior)\\b")
    private val EFECTIVO = Regex("\\b(?:efectivo|en mano|cash)\\b")
    private val ZELLE = Regex("\\bzelle\\b")
    private val BILLETES = Regex("\\bno\\s+(?:se\\s+)?(?:acepta(?:mos|n)?|cogemos|recibimos)\\s+(?:billetes|menudo)\\b|\\bni\\s+billetes\\b|\\bno\\s+billetes\\b")
    /** Qué billetes: «billetes de a 5 ni de 10» → 5 y 10. */
    private val BILLETES_CUALES = Regex("\\bbilletes\\s+((?:(?:de\\s+)?(?:a\\s+)?\\d{1,3}\\s*(?:pesos|cup|mn)?\\s*(?:,|y|ni|o)?\\s*)+)")

    // «sellado» no cuenta: en comida dice que el envase está cerrado, no que el artículo sea nuevo.
    private val NUEVO = Regex("\\b(?:nuevos?|nuevas?|sin usar|a estrenar|en su caja|0 km|0 milla|cero kilometros?)\\b")
    private val USADO = Regex("\\b(?:usados?|usadas?|de uso|segunda mano|poco uso|casi nuevos?|casi nuevas?)\\b")
    /** «nuevo» en frases que no hablan del estado del artículo. */
    private val NUEVO_NO_ESTADO = Regex("\\b(?:nuevos? (?:ingresos?|productos?|precios?|ofertas?|horario|numero|grupo|surtido|llegada)|lo nuevo|de nuevo|nuevamente|nueva (?:oferta|llegada|mercancia)|nuevo lugar|nuevos? clientes?|nueva tienda)\\b")
    /** Con plazo («garantía de 3 meses») o dicha del artículo («con garantía»); «calidad y garantía» es publicidad. */
    private val GARANTIA = Regex("\\bgarantia(?:\\s+de)?\\s+(\\d{1,2})\\s+(dias?|semanas?|meses|mes|anos?)\\b" +
        "|\\b(?:con|tiene|incluye|lleva|da|damos|doy|ofrecemos)\\s+(?:su\\s+)?garantia\\b|\\bgarantia incluida\\b")

    /**
     * Cómo se vende: «paquete sellado de contramuslos», «jaba de pollo», «pomo de aceite».
     * Solo vale para la línea de su oferta, nunca para todo el anuncio (prueba real de la 0.18).
     */
    private val PRESENTACION = listOf(
        Regex("\\bpaquetes? (?:de [a-z ]{0,25})?sellados?\\b|\\bsellados? al vacio\\b") to "Paquete sellado",
        Regex("\\bpaquetes?\\b") to "Paquete",
        Regex("\\bjabas?\\b") to "Jaba",
        Regex("\\b(?:caja|cajas)\\b(?! (?:de )?(?:herramientas|registro|fuerte|electrica|decodificadora))(?<!en su caja)(?<!en sus cajas)") to "Caja",
        Regex("\\b(?:bolsa|bolsas)\\b") to "Bolsa",
        Regex("\\b(?:pomo|pomos|botella|botellas)\\b") to "Pomo",
        Regex("\\b(?:tubo|tubos)\\b(?= de (?:mortadel+a|jamon|chorizo|queso|salchichon))") to "Tubo",
        Regex("\\b(?:por|la|x|el) (?:libra|lb|kg|kilo)\\b") to "Por peso",
    )

    /** Presentación de una oferta (solo su propio texto), o null si no la dice. */
    fun presentacion(textoOferta: String): Detalle? =
        PRESENTACION.firstOrNull { (r, _) -> r.containsMatchIn(textoOferta) }?.let { Detalle(TipoDetalle.PRESENTACION, it.second) }

    fun analizar(textoNormalizado: String): List<Detalle> {
        val t = textoNormalizado
        val salida = mutableListOf<Detalle>()

        // Domicilio.
        when {
            SIN_DOMICILIO.containsMatchIn(t) -> salida += Detalle(TipoDetalle.DOMICILIO, "Sin domicilio")
            DOMICILIO.containsMatchIn(t) -> {
                val condicion = CONDICION.findAll(t).map { it.groupValues[1].trim() }
                    .firstOrNull { CON_CANTIDAD.containsMatchIn(it) }
                    ?.split(Regex("\\s+(?:si|de ser|pero|y|o|que|para)\\s+"))?.first()
                    ?.split(' ')?.take(7)?.joinToString(" ")?.replace(Regex("\\s+(?:y|o|de|el|la|con|en|por)$"), "")
                val costo = CON_COSTO.find(t)
                val texto = when {
                    GRATIS.containsMatchIn(t) -> "Domicilio gratis"
                    costo != null -> (costo.groupValues.drop(1).firstOrNull { it.isNotEmpty() })
                        ?.let { "Domicilio con costo ($it)" } ?: "Domicilio con costo"
                    else -> "Hace domicilio"
                }
                salida += Detalle(TipoDetalle.DOMICILIO, texto, condicion)
                ZONA.find(t)?.groupValues?.get(1)?.takeIf { it !in ZONAS_NO }?.let {
                    salida += Detalle(TipoDetalle.ZONA, "Entrega en " + it.replaceFirstChar(Char::uppercase))
                }
            }
        }

        // Pago.
        val noTransferencia = NO_TRANSFERENCIA.containsMatchIn(t)
        if (noTransferencia) salida += Detalle(TipoDetalle.PAGO, "Solo efectivo")
        else if (SOLO_TRANSFERENCIA.containsMatchIn(t)) salida += Detalle(TipoDetalle.PAGO, "Solo transferencia")
        else {
            if (EFECTIVO.containsMatchIn(t)) salida += Detalle(TipoDetalle.PAGO, "Efectivo")
            if (TRANSFERENCIA.containsMatchIn(t)) salida += Detalle(TipoDetalle.PAGO, "Transferencia")
        }
        if (ZELLE.containsMatchIn(t)) salida += Detalle(TipoDetalle.PAGO, "Zelle")
        if (DESDE_FUERA.containsMatchIn(t)) salida += Detalle(TipoDetalle.PAGO, "Pago desde el exterior")
        if (BILLETES.containsMatchIn(t)) {
            val cuales = BILLETES_CUALES.find(t)?.groupValues?.get(1)?.let { Regex("\\d{1,3}").findAll(it).map { m -> m.value }.distinct().toList() }.orEmpty()
            salida += Detalle(TipoDetalle.BILLETES, if (cuales.isEmpty()) "No acepta todos los billetes"
                else "No acepta billetes de " + cuales.dropLast(1).joinToString(", ").let { if (it.isEmpty()) cuales.last() else "$it y ${cuales.last()}" })
        }

        // Estado: solo si el texto dice uno y no el otro.
        val sinFrasesNuevo = NUEVO_NO_ESTADO.replace(t, " ")
        val nuevo = NUEVO.containsMatchIn(sinFrasesNuevo)
        val usado = USADO.containsMatchIn(t)
        if (nuevo && !usado) salida += Detalle(TipoDetalle.ESTADO, "Nuevo")
        if (usado && !nuevo) salida += Detalle(TipoDetalle.ESTADO, "Usado")

        GARANTIA.find(t)?.let { m ->
            val n = m.groupValues[1]
            val u = m.groupValues[2]
            salida += Detalle(TipoDetalle.GARANTIA, if (n.isNotEmpty()) "Garantía $n ${unidadTiempo(n, u)}" else "Con garantía")
        }
        return salida
    }

    /**
     * Detalles de cada oferta de una publicación. Lo que dice la línea de una oferta («salchicha
     * 1300, domicilio a partir de 2 paquetes») vale solo para ella; lo que dicen las líneas
     * generales (título, pie: «domicilio gratis y rápido») vale para las ofertas sin condición
     * propia de ese tipo. Decisión del proyecto (3 dic 2026).
     *
     * @param segmentos el texto de cada oferta (Oferta.textoSegmento), en orden.
     */
    fun porOferta(textoNormalizado: String, segmentos: List<String>): List<List<Detalle>> {
        if (segmentos.isEmpty()) return emptyList()
        val lineas = textoNormalizado.split('\n').map { it.trim() }
        // Línea donde empieza cada oferta (varias ofertas pueden compartir línea).
        var desde = 0
        val inicio = segmentos.map { seg ->
            val clave = seg.trim().take(24)
            val i = (desde until lineas.size).firstOrNull { k ->
                val l = lineas[k]
                l.isNotEmpty() && (clave.startsWith(l.take(24)) || l.contains(clave))
            }
            if (i != null) desde = i
            i
        }
        val conocidas = inicio.filterNotNull()
        if (conocidas.isEmpty()) return segmentos.map { listOfNotNull(presentacion(it)) + analizar(textoNormalizado) }
        val primera = conocidas.min()
        val ultima = conocidas.max()
        // Generales: antes de la primera oferta o después de la última. Las líneas sueltas entre
        // ofertas siguen a la oferta de arriba («… en 1300» + «domicilio a partir de 2»).
        val generales = analizar(lineas.filterIndexed { k, _ -> k < primera || k > ultima }.joinToString("\n"))
        return segmentos.indices.map { n ->
            val propia = presentacion(segmentos[n])
            val i = inicio[n] ?: return@map listOfNotNull(propia) + generales
            val fin = (conocidas.filter { it > i }.minOrNull() ?: (ultima + 1)).coerceAtMost(lineas.size)
            val propios = analizar(lineas.subList(i, maxOf(i + 1, fin)).joinToString("\n"))
            combinar(listOfNotNull(propia) + propios, generales)
        }
    }

    /** Para cada tipo, lo propio de la oferta manda; si no dice nada de ese tipo, vale lo general. */
    private fun combinar(propios: List<Detalle>, generales: List<Detalle>): List<Detalle> {
        val tipos = propios.map { it.tipo }.toSet()
        val salida = propios.map { d ->
            // «domicilio a partir de 2» en la línea + «domicilio gratis» en el pie = gratis a partir de 2.
            val gratisGeneral = generales.any { it.tipo == TipoDetalle.DOMICILIO && it.texto == "Domicilio gratis" }
            if (d.tipo == TipoDetalle.DOMICILIO && d.texto == "Hace domicilio" && gratisGeneral) d.copy(texto = "Domicilio gratis") else d
        } + generales.filter { it.tipo !in tipos }
        return salida.sortedBy { it.tipo.ordinal }
    }

    private fun unidadTiempo(n: String, u: String): String {
        val uno = n == "1"
        return when {
            u.startsWith("dia") -> if (uno) "día" else "días"
            u.startsWith("semana") -> if (uno) "semana" else "semanas"
            u.startsWith("mes") -> if (uno) "mes" else "meses"
            else -> if (uno) "año" else "años"
        }
    }

    /** Guardado compacto en la base: una línea por detalle, «TIPO=texto». */
    fun codificar(ds: List<Detalle>): String = ds.joinToString("\n") { "${it.tipo.name}=${it.texto}" + (it.condicion?.let { c -> "|$c" } ?: "") }

    fun decodificar(s: String?): List<Detalle> = s.orEmpty().lineSequence().mapNotNull { l ->
        val i = l.indexOf('=')
        if (i <= 0) null else runCatching {
            val resto = l.substring(i + 1)
            Detalle(TipoDetalle.valueOf(l.substring(0, i)), resto.substringBefore('|'), resto.substringAfter('|', "").ifEmpty { null })
        }.getOrNull()
    }.toList()
}
