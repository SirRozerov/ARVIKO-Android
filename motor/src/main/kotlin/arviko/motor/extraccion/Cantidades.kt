package arviko.motor.extraccion

import arviko.motor.modelo.Cantidad
import arviko.motor.modelo.Tramo
import arviko.motor.modelo.UnidadBase

/**
 * Reconoce cantidades con unidad («5 lb», «1kg», «500 g», «1 l», «cartón de 30»,
 * «2 x 1 kg», «1/2 kg», «medio kilo», «24 latas»). Devuelve todas las encontradas,
 * ordenadas por posición: la primera es la cantidad de la oferta, y todas marcan su
 * número como «ocupado» para que nunca se lea como precio.
 */
object Cantidades {
    private const val LIBRA = 0.45359237

    /** unidad escrita -> (factor a la base, base). */
    val UNIDADES: Map<String, Pair<Double, UnidadBase>> = mapOf(
        "kg" to (1.0 to UnidadBase.KILOGRAMO), "kgs" to (1.0 to UnidadBase.KILOGRAMO),
        "kilo" to (1.0 to UnidadBase.KILOGRAMO), "kilos" to (1.0 to UnidadBase.KILOGRAMO),
        "kilogramo" to (1.0 to UnidadBase.KILOGRAMO), "kilogramos" to (1.0 to UnidadBase.KILOGRAMO),
        "lb" to (LIBRA to UnidadBase.KILOGRAMO), "lbs" to (LIBRA to UnidadBase.KILOGRAMO),
        "libra" to (LIBRA to UnidadBase.KILOGRAMO), "libras" to (LIBRA to UnidadBase.KILOGRAMO),
        "qq" to (100 * LIBRA to UnidadBase.KILOGRAMO), "quintal" to (100 * LIBRA to UnidadBase.KILOGRAMO),
        "quintales" to (100 * LIBRA to UnidadBase.KILOGRAMO),
        "g" to (0.001 to UnidadBase.KILOGRAMO), "gr" to (0.001 to UnidadBase.KILOGRAMO),
        "grs" to (0.001 to UnidadBase.KILOGRAMO), "gramo" to (0.001 to UnidadBase.KILOGRAMO),
        "gramos" to (0.001 to UnidadBase.KILOGRAMO),
        "l" to (1.0 to UnidadBase.LITRO), "lt" to (1.0 to UnidadBase.LITRO), "lts" to (1.0 to UnidadBase.LITRO),
        "litro" to (1.0 to UnidadBase.LITRO), "litros" to (1.0 to UnidadBase.LITRO),
        "ml" to (0.001 to UnidadBase.LITRO), "galon" to (3.785411784 to UnidadBase.LITRO),
        "galones" to (3.785411784 to UnidadBase.LITRO),
        "u" to (1.0 to UnidadBase.UNIDAD), "unidad" to (1.0 to UnidadBase.UNIDAD),
        "unidades" to (1.0 to UnidadBase.UNIDAD), "unid" to (1.0 to UnidadBase.UNIDAD),
        "uds" to (1.0 to UnidadBase.UNIDAD), "docena" to (12.0 to UnidadBase.UNIDAD),
        "docenas" to (12.0 to UnidadBase.UNIDAD),
        // Envases contables: «24 latas» son 24 unidades.
        "lata" to (1.0 to UnidadBase.UNIDAD), "latas" to (1.0 to UnidadBase.UNIDAD),
        "botella" to (1.0 to UnidadBase.UNIDAD), "botellas" to (1.0 to UnidadBase.UNIDAD),
        "pomo" to (1.0 to UnidadBase.UNIDAD), "pomos" to (1.0 to UnidadBase.UNIDAD),
        "sobre" to (1.0 to UnidadBase.UNIDAD), "sobres" to (1.0 to UnidadBase.UNIDAD),
        "rollo" to (1.0 to UnidadBase.UNIDAD), "rollos" to (1.0 to UnidadBase.UNIDAD),
        "paquetes" to (1.0 to UnidadBase.UNIDAD), "cajas" to (1.0 to UnidadBase.UNIDAD),
        "bolsas" to (1.0 to UnidadBase.UNIDAD),
    )

    /** Unidades «grandes»: con ellas «1,500» es más probable que sea 1,5 que 1500. */
    private val UNIDADES_GRANDES = setOf(UnidadBase.KILOGRAMO, UnidadBase.LITRO)

    /** Envases cuyo número va detrás: «cartón de 30». No se asume contenido de «un mazo». */
    private val ENVASES = setOf("carton", "cartones", "caja", "paquete", "pqt", "bolsa", "saco", "blister")

    private val alternativaUnidades = UNIDADES.keys.sortedByDescending { it.length }.joinToString("|") { Regex.escape(it) }
    private const val NUM = "\\d{1,3}(?:[.,]\\d{3})+|\\d+(?:[.,]\\d{1,3})?"
    private const val ANTES = "(?<![\\p{L}\\d.,/])"
    private const val DESPUES = "(?![\\p{L}\\d])"

    private val patronMultiple = Regex("$ANTES(\\d{1,3})\\s*x\\s*($NUM)\\s*($alternativaUnidades)$DESPUES")
    private val patronFraccion = Regex("$ANTES(\\d)\\s*/\\s*(\\d{1,2})\\s*($alternativaUnidades)$DESPUES")
    private val patronMedio = Regex("\\b(medio|media|un cuarto de|cuarto de)\\s+(kilo|kg|libra|lb|litro|l)$DESPUES")
    private val patronCantidad = Regex("$ANTES($NUM)\\s*(?:x\\s*)?($alternativaUnidades)$DESPUES")
    private val patronEnvase = Regex("\\b(${ENVASES.joinToString("|")})\\s+de\\s+(\\d{1,3})(?![\\d.,])(?:\\s*(?:u|unidades|huevos))?")
    private val patronDocenaSuelta = Regex("(?<![\\p{L}\\d])(una|media)\\s+docena\\b")
    private val tresCifras = Regex("\\d{1,3}[.,]\\d{3}")
    /** «fili de huevo», «cartón de huevos», «medio fili»: en Cuba un fili (cartón) trae 30 huevos. 0.20. */
    private val patronFili = Regex("(?<![\\p{L}])(?:(medio|media|mitad de(?: un)?)\\s+)?(fili|filis|file|files|carton|cartones)(?![\\p{L}])(?!\\s+de\\s+\\d)")

    /** Unidades que sí se cuentan por cientos (hojas, piezas…): no se descartan por ser números grandes. */
    private val CONTEOS_REALES = setOf("u", "unidades", "unidad", "uds", "hojas", "pcs", "piezas", "tabletas", "capsulas", "sobres")

    /** «i5-1335u», «i7 12700h»: modelos de procesador, no cantidades («1335 u»). */
    private val patronModeloCpu = Regex("\\b(?:i[3579]|ryzen\\s*\\d)[\\s-]*\\d{3,5}[a-z]{0,2}\\b")

    fun buscar(texto: String): List<Cantidad> {
        val salida = mutableListOf<Cantidad>()
        val modelos = patronModeloCpu.findAll(texto).map { Tramo(it.range.first, it.range.last + 1) }.toList()
        fun libre(t: Tramo) = salida.none { solapa(it.tramo, t) } && modelos.none { solapa(it, t) }
        fun agregar(valor: Double, unidad: String, inicio: Int, fin: Int, original: Double = valor, nota: String? = null) {
            val tramo = Tramo(inicio, fin)
            if (valor <= 0.0 || !libre(tramo)) return
            // «300 xu» es «300 por unidad» (precio), no 300 unidades.
            if (unidad == "u" && texto.substring(inicio, fin).contains('x')) return
            // «en 1,200 pomo de 550g», «4500 rollo de…»: un número redondo y grande delante de un envase
            // es el precio de la línea, no cuántos envases hay (prueba real de la 0.10).
            if (UNIDADES.getValue(unidad).second == UnidadBase.UNIDAD && unidad !in CONTEOS_REALES &&
                valor >= 500 && valor % 50 == 0.0) return
            val (factor, base) = UNIDADES.getValue(unidad)
            salida += Cantidad(limpiar(valor * factor), base, original, unidad, tramo, nota)
        }

        for (m in patronMultiple.findAll(texto)) {
            val n = m.groupValues[1].toDouble()
            val v = Numeros.aNumero(m.groupValues[2]) ?: continue
            agregar(n * v, m.groupValues[3], m.range.first, m.range.last + 1)
        }
        for (m in patronFraccion.findAll(texto)) {
            val den = m.groupValues[2].toDouble()
            if (den == 0.0) continue
            val v = m.groupValues[1].toDouble() / den
            agregar(v, m.groupValues[3], m.range.first, m.range.last + 1)
        }
        for (m in patronMedio.findAll(texto)) {
            val v = if (m.groupValues[1].contains("cuarto")) 0.25 else 0.5
            agregar(v, m.groupValues[2], m.range.first, m.range.last + 1)
        }
        for (m in patronCantidad.findAll(texto)) {
            val unidad = m.groupValues[2]
            val (valor, nota) = leerCantidad(m.groupValues[1], UNIDADES.getValue(unidad)) ?: continue
            agregar(valor, unidad, m.range.first, m.range.last + 1, nota = nota)
        }
        for (m in patronEnvase.findAll(texto)) {
            val tramo = Tramo(m.range.first, m.range.last + 1)
            if (!libre(tramo)) continue
            val valor = m.groupValues[2].toDouble()
            if (valor <= 0.0) continue
            salida += Cantidad(valor, UnidadBase.UNIDAD, valor, m.groupValues[1], tramo)
        }
        if ("huevo" in texto) for (m in patronFili.findAll(texto)) {
            val tramo = Tramo(m.range.first, m.range.last + 1)
            if (!libre(tramo)) continue
            val valor = if (m.groupValues[1].isNotEmpty()) 15.0 else 30.0
            salida += Cantidad(valor, UnidadBase.UNIDAD, valor, m.groupValues[2], tramo)
        }
        for (m in patronDocenaSuelta.findAll(texto)) {
            val tramo = Tramo(m.range.first, m.range.last + 1)
            if (!libre(tramo)) continue
            val valor = if (m.groupValues[1] == "media") 6.0 else 12.0
            salida += Cantidad(valor, UnidadBase.UNIDAD, valor / 12.0, "docena", tramo)
        }
        return salida.sortedBy { it.tramo.inicio }
    }

    /**
     * En cantidades la coma es decimal. «1.500 g» son 1500 g (miles), pero «1,500 kg»
     * se lee como 1,5 kg: 1500 kg en una venta minorista es inverosímil. Se avisa.
     */
    private fun leerCantidad(bruto: String, unidad: Pair<Double, UnidadBase>): Pair<Double, String?>? {
        val (factor, base) = unidad
        if (tresCifras.matches(bruto) && base in UNIDADES_GRANDES && factor >= 0.4) {
            val v = bruto.replace(',', '.').toDoubleOrNull() ?: return null
            return v to "separador ambiguo en «$bruto»: se lee como decimal"
        }
        return Numeros.aNumero(bruto)?.let { it to null }
    }

    /** Quita el ruido binario de la multiplicación (2.2679618500000003 -> 2.26796185). */
    private fun limpiar(v: Double): Double = Math.round(v * 1e9) / 1e9

    fun solapa(a: Tramo, b: Tramo): Boolean = a.inicio < b.fin && b.inicio < a.fin
}
