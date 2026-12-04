package arviko.motor.importacion

import java.io.Reader

/**
 * Lector JSON en flujo: recorre un objeto raíz sin cargar el archivo entero en memoria.
 * Las exportaciones de grupos grandes pueden pesar cientos de MB; aquí solo se
 * mantiene en memoria UN mensaje cada vez.
 *
 * Uso: `recorrerObjetoRaiz { clave -> ... }`. Para cada clave, el llamador decide si
 * lee el valor completo (`leerValor()`), si recorre un array elemento a elemento
 * (`recorrerArray { leerValor() }`) o si lo salta (`saltarValor()`).
 */
class LectorJsonFlujo(private val entrada: Reader) {
    private var siguiente: Int = -2
    @PublishedApi internal var posicionInterna: Long = 0
    val posicion: Long get() = posicionInterna

    @PublishedApi internal fun mirar(): Int {
        if (siguiente == -2) siguiente = entrada.read()
        return siguiente
    }

    @PublishedApi internal fun tomar(): Int {
        val c = mirar(); siguiente = -2; if (c >= 0) posicionInterna++; return c
    }

    @PublishedApi internal fun espacios() {
        while (true) {
            val c = mirar()
            if (c == ' '.code || c == '\t'.code || c == '\n'.code || c == '\r'.code || c == 0xFEFF) tomar() else return
        }
    }

    @PublishedApi internal fun esperar(car: Char) {
        espacios()
        val c = tomar()
        if (c != car.code) throw ErrorJson(if (c < 0) "el archivo termina antes de tiempo (¿exportación incompleta?)" else "se esperaba '$car' en la posición $posicion")
    }

    /** `inline` para que el llamador pueda suspender dentro (guardar en la base mientras lee). */
    inline fun recorrerObjetoRaiz(alClave: (String) -> Unit) {
        esperar('{')
        espacios()
        if (mirar() == '}'.code) { tomar(); return }
        while (true) {
            espacios()
            val clave = cadena()
            esperar(':')
            espacios()
            alClave(clave)
            espacios()
            when (tomar()) {
                ','.code -> continue
                '}'.code -> { espacios(); if (mirar() >= 0) throw ErrorJson("contenido extra tras el JSON"); return }
                -1 -> throw ErrorJson("el archivo termina antes de tiempo (¿exportación incompleta?)")
                else -> throw ErrorJson("se esperaba ',' o '}' en la posición $posicion")
            }
        }
    }

    inline fun recorrerArray(alElemento: () -> Unit) {
        esperar('[')
        espacios()
        if (mirar() == ']'.code) { tomar(); return }
        while (true) {
            espacios()
            alElemento()
            espacios()
            when (tomar()) {
                ','.code -> continue
                ']'.code -> return
                -1 -> throw ErrorJson("el archivo termina antes de tiempo (¿exportación incompleta?)")
                else -> throw ErrorJson("se esperaba ',' o ']' en la posición $posicion")
            }
        }
    }

    fun esArray(): Boolean { espacios(); return mirar() == '['.code }

    fun saltarValor() { leerValor(0) }

    fun leerValor(): Any? = leerValor(0)

    private fun leerValor(prof: Int): Any? {
        if (prof > PROFUNDIDAD_MAXIMA) throw ErrorJson("anidamiento demasiado profundo")
        espacios()
        return when (val c = mirar()) {
            '{'.code -> objeto(prof)
            '['.code -> lista(prof)
            '"'.code -> cadena()
            't'.code -> literal("true", true)
            'f'.code -> literal("false", false)
            'n'.code -> literal("null", null)
            -1 -> throw ErrorJson("el archivo termina antes de tiempo (¿exportación incompleta?)")
            else -> if (c == '-'.code || c.toChar().isDigit()) numero() else throw ErrorJson("valor no válido en la posición $posicion")
        }
    }

    private fun literal(palabra: String, v: Any?): Any? {
        for (ch in palabra) if (tomar() != ch.code) throw ErrorJson("valor no válido en la posición $posicion")
        return v
    }

    private fun objeto(prof: Int): Map<String, Any?> {
        val m = LinkedHashMap<String, Any?>()
        tomar(); espacios()
        if (mirar() == '}'.code) { tomar(); return m }
        while (true) {
            espacios()
            val k = cadena()
            esperar(':')
            m[k] = leerValor(prof + 1)
            espacios()
            when (tomar()) {
                ','.code -> continue
                '}'.code -> return m
                -1 -> throw ErrorJson("el archivo termina antes de tiempo (¿exportación incompleta?)")
                else -> throw ErrorJson("se esperaba ',' o '}' en la posición $posicion")
            }
        }
    }

    private fun lista(prof: Int): List<Any?> {
        val l = ArrayList<Any?>()
        tomar(); espacios()
        if (mirar() == ']'.code) { tomar(); return l }
        while (true) {
            l += leerValor(prof + 1)
            espacios()
            when (tomar()) {
                ','.code -> continue
                ']'.code -> return l
                -1 -> throw ErrorJson("el archivo termina antes de tiempo (¿exportación incompleta?)")
                else -> throw ErrorJson("se esperaba ',' o ']' en la posición $posicion")
            }
        }
    }

    @PublishedApi internal fun cadena(): String {
        espacios()
        if (tomar() != '"'.code) throw ErrorJson("se esperaba una cadena en la posición $posicion")
        val sb = StringBuilder()
        while (true) {
            val c = tomar()
            when {
                c < 0 -> throw ErrorJson("el archivo termina antes de tiempo (¿exportación incompleta?)")
                c == '"'.code -> return sb.toString()
                c == '\\'.code -> when (val e = tomar()) {
                    '"'.code, '\\'.code, '/'.code -> sb.append(e.toChar())
                    'b'.code -> sb.append('\b'); 'f'.code -> sb.append('\u000C')
                    'n'.code -> sb.append('\n'); 'r'.code -> sb.append('\r'); 't'.code -> sb.append('\t')
                    'u'.code -> {
                        val hex = CharArray(4) { val h = tomar(); if (h < 0) throw ErrorJson("escape \\u incompleto"); h.toChar() }
                        sb.append(String(hex).toIntOrNull(16)?.toChar() ?: throw ErrorJson("escape \\u no válido"))
                    }
                    else -> throw ErrorJson("escape no válido")
                }
                c < 0x20 -> throw ErrorJson("carácter de control en cadena")
                else -> {
                    if (sb.length >= MAX_CADENA) throw ErrorJson("cadena demasiado larga (más de $MAX_CADENA caracteres)")
                    sb.append(c.toChar())
                }
            }
        }
    }

    private fun numero(): Double {
        val sb = StringBuilder()
        while (true) {
            val c = mirar()
            if (c >= 0 && (c.toChar().isDigit() || c.toChar() in "+-.eE")) sb.append(tomar().toChar()) else break
        }
        return sb.toString().toDoubleOrNull() ?: throw ErrorJson("número no válido en la posición $posicion")
    }

    companion object {
        private const val PROFUNDIDAD_MAXIMA = 64
        /** Ninguna cadena de una exportación razonable supera 1 MB. */
        const val MAX_CADENA = 1_000_000
    }
}
