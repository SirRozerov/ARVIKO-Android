package arviko.datos

/**
 * Lo que falta de una lectura cortada: cuándo empezó y los tramos de fechas sin terminar
 * (arriba, abajo, id del mensaje por el que iba). Formato «v2;inicio;arriba:abajo:id;…»; también
 * lee el antiguo «inicio,id,abajo» (un solo tramo).
 */
data class Pendiente(val inicio: Long, val tramos: List<Triple<Long, Long, Long>>) {
    companion object {
        fun leer(s: String?): Pendiente? {
            if (s.isNullOrBlank()) return null
            if (s.startsWith("v2;")) {
                val partes = s.split(';')
                val inicio = partes.getOrNull(1)?.toLongOrNull() ?: return null
                val tramos = partes.drop(2).mapNotNull { t ->
                    val n = t.split(':').mapNotNull { it.toLongOrNull() }
                    if (n.size == 3 && n[0] > n[1]) Triple(n[0], n[1], n[2]) else null
                }
                return Pendiente(inicio, tramos)
            }
            val n = s.split(',').mapNotNull { it.toLongOrNull() }.takeIf { it.size == 3 } ?: return null
            return Pendiente(n[0], listOf(Triple(n[0], n[2], n[1])))
        }
    }
}
