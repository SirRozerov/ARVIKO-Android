package arviko.datos

import arviko.motor.importacion.Json

/** Resultado de «Buscar actualizaciones». */
sealed interface EstadoActualizacion {
    data class Nueva(val version: String, val enlace: String) : EstadoActualizacion
    data object AlDia : EstadoActualizacion
    /** No se pudo comprobar (sin conexión, repositorio no público, respuesta rara). */
    data class NoSePudo(val motivo: String) : EstadoActualizacion
}

/**
 * Comprobación de versión nueva en GitHub. La app solo se conecta cuando el usuario pulsa
 * «Buscar actualizaciones»: una petición GET a la lista pública de lanzamientos, sin tokens ni
 * datos del usuario, y nunca descarga ni instala nada (decisión del proyecto, 3 dic 2026).
 */
object Actualizaciones {
    const val REPOSITORIO = "SirRozerov/ARVIKO-Android"
    /** Incluye las versiones de prueba (prerelease): hoy todas lo son. */
    const val URL_API = "https://api.github.com/repos/$REPOSITORIO/releases?per_page=10"
    const val URL_LANZAMIENTOS = "https://github.com/$REPOSITORIO/releases"

    /** Tamaño máximo que se lee de la respuesta de GitHub (una lista de versiones ocupa unos KB). */
    const val MAX_RESPUESTA = 512 * 1024

    /** Solo se abren enlaces de las versiones de este repositorio en github.com; si no, la lista general. */
    fun enlaceSeguro(url: String?): String =
        url?.takeIf { it.startsWith("https://github.com/$REPOSITORIO/releases/") && it.none { c -> c.isWhitespace() } }
            ?: URL_LANZAMIENTOS

    /** «0.9.3-prueba» o «v0.9.3-prueba» → [0, 9, 3]. */
    fun numeros(v: String): List<Int> =
        v.trim().removePrefix("v").substringBefore('-').split('.').mapNotNull { it.toIntOrNull() }

    /** true si [candidata] es posterior a [instalada] (compara 0.9.10 > 0.9.9). */
    fun esPosterior(candidata: String, instalada: String): Boolean {
        val a = numeros(candidata); val b = numeros(instalada)
        if (a.isEmpty() || b.isEmpty()) return false
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }; val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }

    /**
     * Interpreta la respuesta HTTP de la API de GitHub. [codigo] = código HTTP; [cuerpo] = JSON.
     * Elige el lanzamiento publicado (no borrador) con la versión más alta.
     */
    fun interpretar(codigo: Int, cuerpo: String?, instalada: String): EstadoActualizacion {
        if (codigo == 404) return EstadoActualizacion.NoSePudo("la página de versiones no es pública todavía")
        if (codigo == 403 || codigo == 429) return EstadoActualizacion.NoSePudo("GitHub limitó las consultas; prueba más tarde")
        if (codigo !in 200..299 || cuerpo == null) return EstadoActualizacion.NoSePudo("respuesta inesperada de GitHub ($codigo)")
        val lista = runCatching { Json.leer(cuerpo) as? List<*> }.getOrNull()
            ?: return EstadoActualizacion.NoSePudo("respuesta inesperada de GitHub")
        val versiones = lista.mapNotNull { it as? Map<*, *> }
            .filter { it["draft"] != true }
            .mapNotNull { r -> (r["tag_name"] as? String)?.take(40)?.let { it to enlaceSeguro(r["html_url"] as? String) } }
        val mejor = versiones.filter { numeros(it.first).isNotEmpty() }.maxWithOrNull { a, b ->
            when { esPosterior(a.first, b.first) -> 1; esPosterior(b.first, a.first) -> -1; else -> 0 }
        } ?: return EstadoActualizacion.AlDia
        return if (esPosterior(mejor.first, instalada)) EstadoActualizacion.Nueva(mejor.first.removePrefix("v"), mejor.second)
        else EstadoActualizacion.AlDia
    }
}
