package arviko.motor.tendencias

import arviko.motor.normalizacion.Texto

/**
 * Municipios de Cuba, para etiquetar cada grupo con su ciudad. La ciudad es del GRUPO (la
 * elige el usuario; aquí solo se sugiere por el nombre), no se adivina de cada anuncio.
 * Decisión del proyecto (3 dic 2026): ARVIKO es local, los precios y la tasa no se mezclan entre ciudades.
 */
object Ciudades {
    /** Grupos que reúnen varias ciudades: cuentan en Buscar, no en la tasa de ninguna ciudad. */
    const val VARIAS = "Varias ciudades"

    val PROVINCIAS: Map<String, List<String>> = linkedMapOf(
        "Pinar del Río" to listOf("Pinar del Río", "Sandino", "Mantua", "Minas de Matahambre", "Viñales", "La Palma", "Los Palacios",
            "Consolación del Sur", "San Luis (Pinar del Río)", "San Juan y Martínez", "Guane"),
        "Artemisa" to listOf("Artemisa", "Bahía Honda", "Mariel", "Guanajay", "Caimito", "Bauta", "San Antonio de los Baños",
            "Güira de Melena", "Alquízar", "Candelaria", "San Cristóbal"),
        "La Habana" to listOf("La Habana", "Playa", "Plaza de la Revolución", "Centro Habana", "La Habana Vieja", "Regla",
            "La Habana del Este", "Guanabacoa", "San Miguel del Padrón", "Diez de Octubre", "Cerro", "Marianao", "La Lisa",
            "Boyeros", "Arroyo Naranjo", "Cotorro"),
        "Mayabeque" to listOf("San José de las Lajas", "Bejucal", "Jaruco", "Santa Cruz del Norte", "Madruga", "Nueva Paz",
            "San Nicolás", "Güines", "Melena del Sur", "Batabanó", "Quivicán"),
        "Matanzas" to listOf("Matanzas", "Cárdenas", "Varadero", "Martí", "Colón", "Perico", "Jovellanos", "Pedro Betancourt", "Limonar",
            "Unión de Reyes", "Ciénaga de Zapata", "Jagüey Grande", "Calimete", "Los Arabos"),
        "Cienfuegos" to listOf("Cienfuegos", "Aguada de Pasajeros", "Rodas", "Palmira", "Lajas", "Cruces", "Cumanayagua", "Abreus"),
        "Villa Clara" to listOf("Santa Clara", "Corralillo", "Quemado de Güines", "Sagua la Grande", "Encrucijada", "Camajuaní",
            "Caibarién", "Remedios", "Placetas", "Cifuentes", "Santo Domingo", "Ranchuelo", "Manicaragua"),
        "Sancti Spíritus" to listOf("Sancti Spíritus", "Yaguajay", "Jatibonico", "Taguasco", "Cabaiguán", "Fomento", "Trinidad", "La Sierpe"),
        "Ciego de Ávila" to listOf("Ciego de Ávila", "Chambas", "Morón", "Bolivia", "Primero de Enero", "Ciro Redondo", "Florencia",
            "Majagua", "Venezuela", "Baraguá"),
        "Camagüey" to listOf("Camagüey", "Carlos Manuel de Céspedes", "Esmeralda", "Sierra de Cubitas", "Minas", "Nuevitas", "Guáimaro",
            "Sibanicú", "Florida", "Vertientes", "Jimaguayú", "Najasa", "Santa Cruz del Sur"),
        "Las Tunas" to listOf("Las Tunas", "Manatí", "Puerto Padre", "Jesús Menéndez", "Majibacoa", "Jobabo", "Colombia", "Amancio"),
        "Holguín" to listOf("Holguín", "Gibara", "Rafael Freyre", "Banes", "Antilla", "Báguanos", "Calixto García", "Cacocum",
            "Urbano Noris", "Cueto", "Mayarí", "Frank País", "Sagua de Tánamo", "Moa"),
        "Granma" to listOf("Bayamo", "Manzanillo", "Río Cauto", "Cauto Cristo", "Jiguaní", "Yara", "Campechuela", "Media Luna",
            "Niquero", "Pilón", "Bartolomé Masó", "Buey Arriba", "Guisa"),
        "Santiago de Cuba" to listOf("Santiago de Cuba", "Contramaestre", "Mella", "San Luis (Santiago de Cuba)", "Segundo Frente",
            "Songo-La Maya", "Palma Soriano", "Tercer Frente", "Guamá"),
        "Guantánamo" to listOf("Guantánamo", "El Salvador", "Manuel Tames", "Yateras", "Baracoa", "Maisí", "Imías",
            "San Antonio del Sur", "Caimanera", "Niceto Pérez"),
        "Isla de la Juventud" to listOf("Isla de la Juventud", "Nueva Gerona"),
    )

    val TODAS: List<String> = PROVINCIAS.values.flatten()

    private fun clave(s: String) = Texto.normalizar(s.substringBefore(" (")).replace('\n', ' ').trim()

    /** Nombres que, sueltos, son también palabras corrientes en nombres de grupos: no se sugieren solos. */
    private val AMBIGUAS = setOf("playa", "regla", "cerro", "minas", "florida", "bolivia", "venezuela", "colombia", "esmeralda",
        "remedios", "mella", "moa", "lajas", "cruces", "perico", "marti", "yara")

    /**
     * Ciudad sugerida por el nombre del grupo («💥 Ofertas de Colón 🍕» → «Colón»), o null.
     * Prefiere el nombre más largo («Sagua la Grande» antes que nada más corto).
     */
    fun sugerir(nombreGrupo: String): String? {
        val texto = " " + Texto.normalizar(nombreGrupo).replace('\n', ' ') + " "
        return TODAS.asSequence()
            .map { it to clave(it) }
            .filter { (_, c) -> c.isNotEmpty() && texto.contains(" $c ") }
            .filter { (_, c) -> c !in AMBIGUAS || texto.contains(" de $c ") || texto.contains(" en $c ") }
            .maxByOrNull { (_, c) -> c.length }?.first
    }

    /** Busca municipios por lo escrito («cardenas» → «Cárdenas»), para el selector. */
    fun buscar(texto: String): List<String> {
        val q = Texto.normalizar(texto).trim()
        if (q.isEmpty()) return TODAS
        return TODAS.filter { clave(it).contains(q) || Texto.normalizar(it).contains(q) }
    }
}
