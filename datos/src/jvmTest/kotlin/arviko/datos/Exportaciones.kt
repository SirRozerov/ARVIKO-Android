package arviko.datos

import java.io.File
import java.time.LocalDate
import java.time.ZoneOffset

/** Generador de exportaciones ficticias de Telegram Desktop para las pruebas. */
object Exportaciones {
    data class M(val id: Long, val dia: LocalDate, val texto: String, val tipo: String = "message",
                 val reenviado: Boolean = false, val editado: Boolean = false, val hora: Int = 10)

    fun json(nombre: String, mensajes: List<M>, tipo: String? = "private_supergroup", chatId: Long? = 4242): String = buildString {
        append("{")
        append("\"name\":\"").append(nombre).append("\",")
        if (tipo != null) append("\"type\":\"").append(tipo).append("\",")
        if (chatId != null) append("\"id\":").append(chatId).append(",")
        append("\"messages\":[")
        mensajes.forEachIndexed { i, m ->
            if (i > 0) append(",")
            val unix = m.dia.atTime(m.hora, 0).toEpochSecond(ZoneOffset.UTC)
            append("{\"id\":").append(m.id).append(",\"type\":\"").append(m.tipo).append("\",")
            append("\"date\":\"").append(m.dia).append("T").append("%02d".format(m.hora)).append(":00:00\",")
            append("\"date_unixtime\":\"").append(unix).append("\",")
            append("\"from\":\"Vendedor Secreto\",\"from_id\":\"user99999\",")
            if (m.reenviado) append("\"forwarded_from\":\"Canal X\",")
            if (m.editado) append("\"edited\":\"").append(m.dia).append("T23:00:00\",")
            append("\"text\":\"").append(m.texto.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n")).append("\"}")
        }
        append("]}")
    }

    fun escribir(dir: File, nombreArchivo: String, contenido: String): File =
        File(dir, nombreArchivo).also { it.writeText(contenido) }
}
