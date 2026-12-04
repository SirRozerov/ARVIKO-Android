package arviko.motor.importacion

import arviko.motor.modelo.Publicacion
import java.io.BufferedReader
import kotlin.coroutines.Continuation
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.coroutines.startCoroutine
import java.io.InputStream
import java.io.InputStreamReader
import java.security.DigestInputStream
import java.security.MessageDigest
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

class ErrorImportacion(mensaje: String) : Exception(mensaje)

data class Importacion(
    val grupo: String,
    val tipoChat: String,
    val huellaArchivo: String,
    val publicaciones: List<Publicacion>,
    val ignorados: Int,
    val avisos: List<String>,
)

/**
 * Importa el `result.json` que exporta Telegram Desktop (port de `importador.py`).
 *
 * Es la vía alternativa a TDLib que recomienda el estudio v4: no usa la API de
 * Telegram, no pide credenciales ni abre sesiones.
 *
 * Privacidad: de cada mensaje solo se conservan id, fecha y texto. Se descartan
 * `from`, `from_id`, reenvíos, respuestas, y las entidades de tipo mención, correo,
 * teléfono y enlace con texto. Los mensajes de servicio y sin texto se ignoran.
 */
/** Datos de la cabecera de la exportación. */
data class CabeceraExportacion(val nombre: String?, val tipo: String?, val chatId: Long?)

/** Mensaje aceptado, ya sin identidades. */
data class MensajeExportado(
    val idOrigen: Long,
    /** Instante exacto (de `date_unixtime`), en segundos UTC. */
    val fechaHoraUtc: Long?,
    /** Día tal como lo mostraba Telegram al exportar (de `date`). */
    val fecha: LocalDate?,
    val texto: String,
    val editado: Boolean,
)

enum class MotivoIgnorado { SERVICIO, SIN_TEXTO, REENVIADO, ID_REPETIDO, DEMASIADO_LARGO }

data class ResumenLectura(
    val cabecera: CabeceraExportacion,
    val huellaArchivo: String,
    val leidos: Int,
    val aceptados: Int,
    val ignorados: Map<MotivoIgnorado, Int>,
    val avisos: List<String>,
    /** Primer y último instante (UTC) de los mensajes aceptados: el rango que cubre la exportación. */
    val desdeUtc: Long?,
    val hastaUtc: Long?,
    /** Ids de TODOS los mensajes presentes (aceptados o no): sirve para detectar borrados. */
    val idsPresentes: Set<Long> = emptySet(),
)

object ImportadorTelegramDesktop {
    private const val MAX_ENTIDADES = 500
    private const val MAX_TEXTO_ENTIDAD = 4096
    /** Un anuncio real no llega a 64 000 caracteres; lo que lo supere se ignora. */
    const val MAX_TEXTO_MENSAJE = 64_000
    private val TIPOS_PROHIBIDOS = setOf("mention", "mention_name", "email", "phone", "text_link")
    private val FECHA_ISO = Regex("^(\\d{4})-(\\d{2})-(\\d{2})(?:[T ](\\d{2}):(\\d{2})(?::(\\d{2}))?(?:\\.\\d+)?(?:Z|[+-]\\d{2}:?\\d{2})?)?$")

    /** Únicos tipos de chat que admite la v1 (solo grupos). */
    val TIPOS_GRUPO = setOf("private_group", "private_supergroup", "public_supergroup")
    private val TIPOS_CANAL = setOf("public_channel", "private_channel", "channel")

    /**
     * Recorre una exportación en flujo y entrega cada mensaje aceptado a [alMensaje].
     * Nunca guarda nada: solo lee. Lanza [ErrorImportacion] si la exportación no sirve;
     * como el error puede aparecer al final (archivo cortado), quien guarde datos debe
     * hacer antes una pasada de validación con un [alMensaje] vacío.
     */
    fun leer(entrada: InputStream, alMensaje: (CabeceraExportacion, MensajeExportado) -> Unit): ResumenLectura =
        sinSuspender { leerSuspendiendo(entrada) { c, m -> alMensaje(c, m) } }

    /** Igual que [leer], pero [alMensaje] puede suspender (p. ej. escribir en Room). */
    suspend fun leerSuspendiendo(entrada: InputStream, alMensaje: suspend (CabeceraExportacion, MensajeExportado) -> Unit): ResumenLectura {
        val digest = MessageDigest.getInstance("SHA-256")
        val lector = LectorJsonFlujo(BufferedReader(InputStreamReader(DigestInputStream(entrada, digest), Charsets.UTF_8)))
        var nombre: String? = null
        var tipo: String? = null
        var chatId: Long? = null
        var vioMensajes = false
        var leidos = 0
        var aceptados = 0
        val ignorados = linkedMapOf<MotivoIgnorado, Int>()
        val avisos = mutableListOf<String>()
        val vistos = HashSet<Long>()
        val presentes = HashSet<Long>()
        var desde: Long? = null
        var hasta: Long? = null
        fun ignorar(m: MotivoIgnorado) { ignorados[m] = (ignorados[m] ?: 0) + 1 }

        try {
            lector.recorrerObjetoRaiz { clave ->
                when (clave) {
                    "name" -> nombre = lector.leerValor() as? String
                    "type" -> tipo = lector.leerValor() as? String
                    "id" -> chatId = (lector.leerValor() as? Double)?.toLong()
                    "messages" -> {
                        validarTipo(tipo)
                        if (!lector.esArray()) throw ErrorImportacion("'messages' no es una lista.")
                        vioMensajes = true
                        val cabecera = CabeceraExportacion(nombre, tipo, chatId)
                        lector.recorrerArray {
                            val m = lector.leerValor()
                            leidos++
                            if (m !is Map<*, *>) throw ErrorImportacion("El mensaje #$leidos no es un objeto.")
                            val id = (m["id"] as? Double)?.toLong() ?: throw ErrorImportacion("El mensaje #$leidos no tiene 'id'.")
                            presentes += id
                            when {
                                m["type"] != "message" -> ignorar(MotivoIgnorado.SERVICIO)
                                m.containsKey("forwarded_from") || m.containsKey("forwarded_from_id") -> ignorar(MotivoIgnorado.REENVIADO)
                                else -> {
                                    val texto = textoDe(m)
                                    when {
                                        texto.isEmpty() -> ignorar(MotivoIgnorado.SIN_TEXTO)
                                        texto.length > MAX_TEXTO_MENSAJE -> ignorar(MotivoIgnorado.DEMASIADO_LARGO)
                                        !vistos.add(id) -> { ignorar(MotivoIgnorado.ID_REPETIDO); avisos += "id repetido $id: se conserva el primero" }
                                        else -> {
                                            val unix = unixDe(m)
                                            val fecha = fechaDe(m)
                                            if (fecha == null) avisos += "mensaje $id sin fecha válida"
                                            if (unix != null && fecha != null) {
                                                val diaUtc = Instant.ofEpochSecond(unix).atOffset(ZoneOffset.UTC).toLocalDate()
                                                if (kotlin.math.abs(diaUtc.toEpochDay() - fecha.toEpochDay()) > 1)
                                                    avisos += "mensaje $id: «date» y «date_unixtime» no coinciden; se usa «date» para el día"
                                            }
                                            unix?.let { u -> desde = minOf(desde ?: u, u); hasta = maxOf(hasta ?: u, u) }
                                            aceptados++
                                            alMensaje(cabecera, MensajeExportado(id, unix, fecha, texto,
                                                editado = m["edited"] != null || m["edited_unixtime"] != null))
                                        }
                                    }
                                }
                            }
                        }
                    }
                    else -> lector.saltarValor()
                }
            }
        } catch (e: ErrorJson) {
            throw ErrorImportacion("El archivo no es JSON válido: ${e.message}")
        }
        if (!vioMensajes) {
            validarTipo(tipo)
            throw ErrorImportacion("Falta la clave 'messages'. ¿Es un result.json de Telegram Desktop?")
        }
        if (leidos == 0) throw ErrorImportacion("'messages' está vacío: no hay nada que importar.")
        if (aceptados == 0) throw ErrorImportacion("Ningún mensaje tiene texto utilizable: el export no contiene publicaciones legibles.")
        val huella = digest.digest().joinToString("") { "%02x".format(it) }
        return ResumenLectura(CabeceraExportacion(nombre, tipo, chatId), huella, leidos, aceptados, ignorados, avisos, desde, hasta, presentes)
    }

    /** Ejecuta un bloque `suspend` que nunca llega a suspender, sin depender de kotlinx-coroutines. */
    private fun <T> sinSuspender(bloque: suspend () -> T): T {
        var resultado: Result<T>? = null
        bloque.startCoroutine(Continuation(EmptyCoroutineContext) { resultado = it })
        return checkNotNull(resultado) { "la lectura suspendió inesperadamente" }.getOrThrow()
    }

    private fun validarTipo(tipo: String?) {
        when {
            tipo == null -> throw ErrorImportacion(
                "La exportación no indica el tipo de chat («type»). Solo se aceptan grupos; vuelve a exportar desde Telegram Desktop.")
            tipo in TIPOS_CANAL -> throw ErrorImportacion("Es la exportación de un canal: ARVIKO v1 solo admite grupos.")
            tipo !in TIPOS_GRUPO -> throw ErrorImportacion("Tipo de chat «$tipo»: ARVIKO v1 solo admite grupos (no chats personales, bots ni mensajes guardados).")
        }
    }

    /**
     * Compatibilidad: importa desde un texto en memoria (pruebas y archivos pequeños).
     * Aplica las mismas reglas que [leer].
     */
    fun importar(contenido: String, nombreManual: String? = null): Importacion {
        val publicaciones = mutableListOf<Publicacion>()
        var grupo = ""
        val r = leer(contenido.byteInputStream()) { cab, m ->
            grupo = nombreManual?.takeIf { it.isNotBlank() } ?: cab.nombre?.takeIf { it.isNotBlank() } ?: "Grupo sin nombre"
            publicaciones += Publicacion(id = "tg:${m.idOrigen}", grupo = grupo, fecha = m.fecha, texto = m.texto)
        }
        return Importacion(grupo, r.cabecera.tipo ?: "desconocido", r.huellaArchivo, publicaciones,
            r.ignorados.values.sum(), r.avisos)
    }

    private fun unixDe(m: Map<*, *>): Long? = when (val u = m["date_unixtime"]) {
        is String -> u.toLongOrNull()
        is Double -> u.toLong()
        else -> null
    }

    /** SHA-256 de los bytes UTF-8 (igual que la huella que calcula [leer]). */
    fun huella(contenido: String): String =
        MessageDigest.getInstance("SHA-256").digest(contenido.toByteArray()).joinToString("") { "%02x".format(it) }

    /** Texto plano sin identidades: primero `text_entities`, si no, `text` (cadena o lista de tramos). */
    fun textoDe(m: Map<*, *>): String {
        val entidades = m["text_entities"]
        if (entidades is List<*> && entidades.isNotEmpty()) {
            val t = unirTramos(entidades)
            if (t.isNotEmpty()) return t
        }
        return when (val t = m["text"]) {
            is String -> t.trim()
            is List<*> -> unirTramos(t)
            else -> ""
        }
    }

    private fun unirTramos(tramos: List<*>): String = tramos.take(MAX_ENTIDADES).mapNotNull { tr ->
        when (tr) {
            is String -> tr.take(MAX_TEXTO_ENTIDAD)
            is Map<*, *> -> if (tr["type"] in TIPOS_PROHIBIDOS) null else (tr["text"] as? String)?.take(MAX_TEXTO_ENTIDAD)
            else -> null
        }
    }.joinToString("").trim()

    /** 'date' ISO validada completa; si no, 'date_unixtime' (UTC); si no, null. Nunca se inventa. */
    fun fechaDe(m: Map<*, *>): LocalDate? {
        (m["date"] as? String)?.trim()?.let { bruto ->
            FECHA_ISO.matchEntire(bruto)?.let { r ->
                runCatching { return LocalDate.of(r.groupValues[1].toInt(), r.groupValues[2].toInt(), r.groupValues[3].toInt()) }
            }
        }
        val unix = when (val u = m["date_unixtime"]) {
            is String -> u.toLongOrNull()
            is Double -> u.toLong()
            else -> null
        } ?: return null
        return runCatching { Instant.ofEpochSecond(unix).atOffset(ZoneOffset.UTC).toLocalDate() }.getOrNull()
    }
}
