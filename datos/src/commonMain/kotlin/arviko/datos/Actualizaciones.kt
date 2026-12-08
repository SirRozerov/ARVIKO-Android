package arviko.datos

import arviko.motor.importacion.Json

/** APK de una versión publicada: dónde está, cuánto pesa y su huella SHA-256 (de las notas de la versión). */
data class ApkPublicado(val url: String, val bytes: Long, val sha256: String)

/** Resultado de «Buscar actualizaciones». */
sealed interface EstadoActualizacion {
    data class Nueva(val version: String, val enlace: String) : EstadoActualizacion
    data object AlDia : EstadoActualizacion
    /** No se pudo comprobar (sin conexión, repositorio no público, respuesta rara). */
    data class NoSePudo(val motivo: String) : EstadoActualizacion
}

/**
 * Comprobación de versión nueva en GitHub: al pulsar «Buscar actualizaciones» y cada 6 horas si
 * el aviso de versiones está encendido (4 dic 2026). Una petición GET a la lista pública de
 * lanzamientos, sin tokens ni datos del usuario. Solo descarga el APK si la persona pulsa
 * «Actualizar ahora» y confirma; instalarlo lo hace siempre Android, con su botón «Instalar».
 */
object Actualizaciones {
    /** Renombrado el 8 dic 2026 (antes «SirRozerov/ARVIKO-Android»; GitHub redirige el nombre viejo). */
    const val REPOSITORIO = "SirRozerov/ARVIKO-Shop"
    /** Nombre anterior: enlaces guardados por versiones viejas siguen siendo válidos (GitHub los redirige). */
    const val REPOSITORIO_ANTERIOR = "SirRozerov/ARVIKO-Android"
    private val REPOSITORIOS = listOf(REPOSITORIO, REPOSITORIO_ANTERIOR)
    /** Incluye también las antiguas versiones de prueba (prerelease); desde la 0.20 son versiones normales. */
    const val URL_API = "https://api.github.com/repos/$REPOSITORIO/releases?per_page=10"
    const val URL_LANZAMIENTOS = "https://github.com/$REPOSITORIO/releases"

    /** Tamaño máximo que se lee de la respuesta de GitHub (una lista de versiones ocupa unos KB). */
    const val MAX_RESPUESTA = 512 * 1024

    /** Solo se abren enlaces de las versiones de este repositorio en github.com; si no, la lista general. */
    fun enlaceSeguro(url: String?): String =
        url?.takeIf { u -> REPOSITORIOS.any { u.startsWith("https://github.com/$it/releases/") } && u.none { c -> c.isWhitespace() } }
            ?: URL_LANZAMIENTOS

    /** Solo se descargan APK de las versiones de este repositorio (GitHub redirige después a su almacén). */
    const val PREFIJO_DESCARGA = "https://github.com/$REPOSITORIO/releases/download/"
    private val PREFIJOS_DESCARGA = REPOSITORIOS.map { "https://github.com/$it/releases/download/" }
    /** Un APK de ARVIKO ronda los 100 MB: más de 400 MB sería raro y no se descarga. */
    const val MAX_APK = 400L * 1024 * 1024

    /**
     * APK publicado en la versión [version] (decisión del proyecto, 4 dic 2026: «Actualizar ahora»).
     * Solo si la versión trae su APK de este repositorio Y su huella SHA-256 en las notas; si falta
     * algo, null y se ofrece ir a GitHub. [cuerpo] = la misma lista de lanzamientos de [URL_API].
     */
    fun apkDe(cuerpo: String?, version: String): ApkPublicado? {
        val lista = runCatching { Json.leer(cuerpo ?: return null) as? List<*> }.getOrNull() ?: return null
        val r = lista.mapNotNull { it as? Map<*, *> }.firstOrNull {
            it["draft"] != true && (it["tag_name"] as? String)?.removePrefix("v") == version.removePrefix("v")
        } ?: return null
        val sha = SHA_NOTAS.find(r["body"] as? String ?: return null)?.groupValues?.get(1)?.lowercase() ?: return null
        val apk = (r["assets"] as? List<*>).orEmpty().mapNotNull { it as? Map<*, *> }.firstOrNull { a ->
            val n = a["name"] as? String ?: ""
            n.startsWith("ARVIKO-Shop") && n.endsWith(".apk")
        } ?: return null
        val url = (apk["browser_download_url"] as? String)?.takeIf { u ->
            PREFIJOS_DESCARGA.any { u.startsWith(it) } && u.none { it.isWhitespace() } && ".." !in u
        } ?: return null
        val bytes = (apk["size"] as? Number)?.toLong()?.takeIf { it in 1..MAX_APK } ?: return null
        return ApkPublicado(url, bytes, sha)
    }

    /** «**SHA-256:** `abc…`» (como lo escribe scripts/subir-version.sh), con o sin negritas y comillas. */
    private val SHA_NOTAS = Regex("SHA-?256[^0-9a-fA-F]{0,12}([0-9a-fA-F]{64})(?![0-9a-fA-F])")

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
