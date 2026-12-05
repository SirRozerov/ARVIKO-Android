package arviko.motor.extraccion

import arviko.motor.normalizacion.Texto

/**
 * Modelo de un teléfono a partir del texto de su oferta: «samsung a15», «iphone 13 pro max»,
 * «moto g play». Con datos reales (5 dic 2026) muchos modelos distintos salían solo como
 * «telefono» y no se podían distinguir ni comparar por modelo. Si no hay modelo claro, null.
 */
object ModelosTelefono {
    /** Marcas que abren un modelo; «galaxy» se escribe a veces sin «samsung». */
    private val MARCAS = setOf("iphone", "samsung", "galaxy", "xiaomi", "redmi", "poco", "motorola", "moto", "huawei",
        "honor", "tecno", "infinix", "oppo", "vivo", "realme", "nokia", "zte", "alcatel", "itel", "pixel", "oneplus")

    /** Palabras que forman parte del nombre del modelo (no lo cierran). */
    private val PARTES = setOf("pro", "max", "plus", "ultra", "lite", "mini", "note", "play", "power", "stylus", "edge",
        "spark", "go", "prime", "neo", "fe", "se", "pop", "camon", "hot", "smart", "nord", "galaxy")

    private val LETRA_Y_CIFRA = Regex("^[a-z]{1,3}\\d{1,4}[a-z]{0,2}$")
    private val ANIO = Regex("^(?:19|20)\\d{2}$")

    fun de(textoNormalizado: String): String? {
        val t = Texto.tokens(textoNormalizado)
        for (i in t.indices) {
            val marca = t[i]
            if (marca !in MARCAS) continue
            val partes = mutableListOf<String>()
            var j = i + 1
            while (j < t.size && partes.size < 4) {
                val p = t[j]
                val ok = when {
                    ANIO.matches(p) -> false
                    LETRA_Y_CIFRA.matches(p) -> true
                    p in PARTES -> true
                    // «iphone 13», «go 2»: un número corto, que no sea un precio («samsung 120 usd»).
                    p.length <= 2 && p.all(Char::isDigit) -> true
                    // «moto g», «galaxy s 23», «moto e»: una letra suelta tras la marca.
                    p.length == 1 && p[0].isLetter() && partes.isEmpty() -> true
                    else -> false
                }
                if (!ok) break
                partes += p
                j++
            }
            // «moto» solo es Motorola si le sigue su serie (g, e, x, z, edge); «moto» suelta es otro producto.
            if (marca == "moto" && partes.firstOrNull() !in setOf("g", "e", "x", "z", "edge")) continue
            // Una sola parte genérica («samsung pro») no es un modelo.
            if (partes.isEmpty() || partes.all { it in PARTES }) continue
            if (partes.size == 1 && partes[0].length == 1 && marca != "moto") continue
            val nombreMarca = if (marca == "galaxy") "samsung galaxy" else marca
            return (listOf(nombreMarca) + partes).joinToString(" ")
        }
        return null
    }
}
