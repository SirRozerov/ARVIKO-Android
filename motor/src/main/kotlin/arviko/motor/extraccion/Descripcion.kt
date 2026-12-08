package arviko.motor.extraccion

import arviko.motor.normalizacion.Texto

/**
 * Lo que el anuncio dice del producto justo detrás de su nombre: el tipo, la marca o el origen
 * («arroz guyanes», «queso gouda aleman vima», «detergente mina»). Se muestra en el título de la oferta
 * para no reducirlo todo a «Arroz» (decisión del proyecto, 5 dic 2026). No cambia el producto con el que
 * se compara: solo es para leer. Null si no hay nada útil.
 */
object Descripcion {
    private const val MAX_PALABRAS = 3

    /** Palabras que cierran la descripción: precio, cantidad, presentación, relleno. */
    private val CORTE = setOf("a", "en", "la", "el", "los", "las", "lo", "por", "x", "para", "con", "y", "o", "e", "al", "que",
        "precio", "precios", "domicilio", "domicilios", "envio", "mensajeria", "paquete", "paquetes", "jaba", "jabas", "java", "javas",
        "caja", "cajas", "bolsa", "bolsas", "pomo", "pomos", "tubo", "lata", "latas", "pqt", "unidad", "unidades", "u", "c/u",
        "cup", "usd", "mn", "mlc", "eur", "euro", "euros", "pesos", "dolares", "se", "solo", "sin", "mas", "muy", "tambien",
        "disponible", "disponibles", "interesados", "contacto", "privado", "pv", "info", "llamar", "escribir", "hay", "tengo",
        "vendo", "venta", "oferta", "ofertas", "nuevo", "nueva", "nuevos", "nuevas", "trae", "traen", "incluye", "aprox", "entre")

    /** Palabras que no dicen nada del producto («grandes», «buena calidad»): se saltan. */
    private val RUIDO = setOf("grande", "grandes", "buen", "buena", "bueno", "buenas", "buenos", "calidad", "rico", "rica", "ricos",
        "ricas", "fresco", "fresca", "frescos", "frescas", "original", "originales", "excelente", "barato", "barata", "sellado",
        "sellada", "sellados", "selladas", "fabrica", "importado", "importada", "riquisimo", "riquisima", "super", "especial")

    /**
     * @param texto texto normalizado del segmento de la oferta.
     * @param inicio índice del primer token del producto en [Texto.tokens] de [texto].
     * @param usados cuántos tokens ocupa el nombre del producto (más su variante).
     * @param otrosProductos formas de productos del léxico: si aparece una, empieza otro producto.
     */
    fun de(texto: String, inicio: Int, usados: Int, otrosProductos: (String) -> Boolean): String? {
        val t = Texto.tokens(texto.substringBefore('\n'))
        if (inicio < 0 || inicio + usados > t.size) return null
        val salida = mutableListOf<String>()
        var j = inicio + usados
        while (j < t.size && salida.size < MAX_PALABRAS) {
            val w = t[j]
            when {
                w.any(Char::isDigit) || w in Cantidades.UNIDADES || w in CORTE || w.length < 2 || otrosProductos(w) -> break
                // «de carbon» sí describe; «de 5 lb» o «de la amarillita», no.
                w == "de" || w == "del" -> {
                    val sig = t.getOrNull(j + 1)
                    if (sig == null || sig.any(Char::isDigit) || sig in CORTE || sig in Cantidades.UNIDADES || sig in RUIDO) break
                    if (salida.size + 2 > MAX_PALABRAS + 1) break
                    salida += w
                }
                w in RUIDO -> {}
                else -> salida += w
            }
            j++
        }
        while (salida.lastOrNull() == "de" || salida.lastOrNull() == "del") salida.removeAt(salida.lastIndex)
        return salida.takeIf { it.isNotEmpty() }?.joinToString(" ")
    }
}
