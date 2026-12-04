package arviko.motor.importacion

/**
 * Lector JSON mínimo (RFC 8259) para no añadir dependencias al motor.
 * Devuelve Map/List/String/Double/Boolean/null. Límite de profundidad para no
 * desbordar la pila con archivos maliciosos.
 */
class ErrorJson(mensaje: String) : Exception(mensaje)

object Json {
    private const val PROFUNDIDAD_MAXIMA = 64

    fun leer(texto: String): Any? {
        val p = Lector(texto)
        p.espacios()
        val valor = p.valor(0)
        p.espacios()
        if (!p.fin()) throw ErrorJson("contenido extra tras el JSON en la posición ${p.i}")
        return valor
    }

    private class Lector(val s: String) {
        var i = 0
        fun fin() = i >= s.length
        fun espacios() { while (i < s.length && s[i] in " \t\r\n﻿") i++ }

        fun valor(prof: Int): Any? {
            if (prof > PROFUNDIDAD_MAXIMA) throw ErrorJson("anidamiento demasiado profundo")
            if (fin()) throw ErrorJson("fin inesperado")
            return when (s[i]) {
                '{' -> objeto(prof)
                '[' -> lista(prof)
                '"' -> cadena()
                't' -> literal("true", true)
                'f' -> literal("false", false)
                'n' -> literal("null", null)
                else -> numero()
            }
        }

        private fun literal(palabra: String, v: Any?): Any? {
            if (!s.startsWith(palabra, i)) throw ErrorJson("valor no válido en la posición $i")
            i += palabra.length; return v
        }

        private fun objeto(prof: Int): Map<String, Any?> {
            val m = LinkedHashMap<String, Any?>()
            i++; espacios()
            if (s.getOrNull(i) == '}') { i++; return m }
            while (true) {
                espacios()
                if (s.getOrNull(i) != '"') throw ErrorJson("se esperaba una clave en la posición $i")
                val k = cadena(); espacios()
                if (s.getOrNull(i) != ':') throw ErrorJson("se esperaba ':' en la posición $i")
                i++; espacios()
                m[k] = valor(prof + 1); espacios()
                when (s.getOrNull(i)) {
                    ',' -> i++
                    '}' -> { i++; return m }
                    else -> throw ErrorJson("se esperaba ',' o '}' en la posición $i")
                }
            }
        }

        private fun lista(prof: Int): List<Any?> {
            val l = ArrayList<Any?>()
            i++; espacios()
            if (s.getOrNull(i) == ']') { i++; return l }
            while (true) {
                espacios(); l += valor(prof + 1); espacios()
                when (s.getOrNull(i)) {
                    ',' -> i++
                    ']' -> { i++; return l }
                    else -> throw ErrorJson("se esperaba ',' o ']' en la posición $i")
                }
            }
        }

        private fun cadena(): String {
            val sb = StringBuilder()
            i++
            while (true) {
                if (fin()) throw ErrorJson("cadena sin cerrar")
                val c = s[i++]
                when {
                    c == '"' -> return sb.toString()
                    c == '\\' -> {
                        if (fin()) throw ErrorJson("escape incompleto")
                        when (val e = s[i++]) {
                            '"', '\\', '/' -> sb.append(e)
                            'b' -> sb.append('\b'); 'f' -> sb.append('\u000C')
                            'n' -> sb.append('\n'); 'r' -> sb.append('\r'); 't' -> sb.append('\t')
                            'u' -> {
                                if (i + 4 > s.length) throw ErrorJson("escape \\u incompleto")
                                sb.append(s.substring(i, i + 4).toIntOrNull(16)?.toChar() ?: throw ErrorJson("escape \\u no válido"))
                                i += 4
                            }
                            else -> throw ErrorJson("escape no válido: \\$e")
                        }
                    }
                    c < ' ' -> throw ErrorJson("carácter de control en cadena")
                    else -> sb.append(c)
                }
            }
        }

        private fun numero(): Double {
            val inicio = i
            while (i < s.length && (s[i].isDigit() || s[i] in "+-.eE")) i++
            return s.substring(inicio, i).toDoubleOrNull() ?: throw ErrorJson("número no válido en la posición $inicio")
        }
    }
}
