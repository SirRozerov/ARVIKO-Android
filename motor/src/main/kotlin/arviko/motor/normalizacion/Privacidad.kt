package arviko.motor.normalizacion

/**
 * Minimización de datos personales de terceros antes de guardar texto.
 *
 * El motor extrae las ofertas del texto completo, pero lo que se PERSISTE para la
 * búsqueda no necesita menciones, enlaces de contacto ni teléfonos de los vendedores
 * (el mensaje original sigue en Telegram y se abre desde el visor). Sigue la línea del
 * importador de Buscador-Colón, que descartaba `from`, `from_id` y menciones `@usuario`.
 */
object Privacidad {
    private val mencion = Regex("(?<![\\p{L}\\d])@[A-Za-z0-9_]{3,}")
    private val enlaceContacto = Regex("(?:https?://)?(?:t\\.me|telegram\\.me|wa\\.me|api\\.whatsapp\\.com)/\\S+", RegexOption.IGNORE_CASE)
    private val correo = Regex("[\\w.+-]+@[\\w-]+\\.[\\w.]+")
    private val telefono = Regex(
        "(?:\\+?53[\\s-]?)?(?<!\\d)(?:5\\d{7}|5\\d{3}[\\s-]\\d{4}|\\d{2}[\\s-]\\d{3}[\\s-]\\d{3})(?!\\d)|(?<!\\d)\\d{8,}(?!\\d)"
    )

    const val MARCA = "[contacto]"

    /** Sustituye menciones, enlaces de contacto, correos y teléfonos por [MARCA]. */
    fun depurar(texto: String): String =
        listOf(enlaceContacto, correo, mencion, telefono).fold(texto) { acc, r -> r.replace(acc, MARCA) }
}
