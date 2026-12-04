package arviko.motor.cumplimiento

/**
 * Filtro de cumplimiento de la v1 (solo grupos), como función pura.
 *
 * NO depende de TDLib: recibe una copia de los campos relevantes. Cuando se integre
 * TDLib (bloqueado hoy), el `TelegramGateway` solo tendrá que rellenar estas clases.
 * Las reglas salen del estudio de viabilidad v4; son decisiones prudentes, no una
 * interpretación oficial de Telegram.
 */
enum class TipoChat { PRIVADO, GRUPO_BASICO, SUPERGRUPO, SECRETO }

data class DatosChat(
    val tipo: TipoChat,
    /** `supergroup.is_channel` */
    val esCanal: Boolean = false,
    /** `supergroup.has_linked_chat` */
    val tieneChatVinculado: Boolean = false,
    /** `supergroupFullInfo.linked_chat_id`; null si no se ha consultado, 0 = ninguno o desconocido. */
    val idChatVinculado: Long? = null,
    /** `supergroup.is_broadcast_group` */
    val esGrupoDifusion: Boolean = false,
    /** `chat.has_protected_content` */
    val contenidoProtegido: Boolean = false,
    /** Elegido por el usuario en ARVIKO. Por defecto, ninguno. */
    val seleccionadoPorUsuario: Boolean = false,
)

data class DatosMensaje(
    /** `message.can_be_saved` */
    val sePuedeGuardar: Boolean,
    /** `message.is_channel_post` */
    val esPublicacionDeCanal: Boolean = false,
    /** `forward_info.origin` es `messageOriginChannel` */
    val reenviadoDesdeCanal: Boolean = false,
    /** Mensaje con autodestrucción (`self_destruct_type` / TTL). */
    val autodestructivo: Boolean = false,
    val tieneTexto: Boolean = true,
)

sealed interface Decision {
    data object Admitir : Decision
    data class Descartar(val motivo: String) : Decision
}

object FiltroCumplimiento {
    /** ¿Puede aparecer este chat en la lista de grupos seleccionables? */
    fun chatElegible(c: DatosChat): Decision = when {
        c.tipo != TipoChat.GRUPO_BASICO && c.tipo != TipoChat.SUPERGRUPO -> Decision.Descartar("no es un grupo")
        c.esCanal -> Decision.Descartar("es un canal")
        c.tieneChatVinculado || (c.idChatVinculado != null && c.idChatVinculado != 0L) ->
            Decision.Descartar("grupo vinculado a un canal")
        c.esGrupoDifusion -> Decision.Descartar("grupo de difusión")
        c.contenidoProtegido -> Decision.Descartar("grupo con contenido protegido")
        else -> Decision.Admitir
    }

    /** ¿Se puede guardar este mensaje en la base local? */
    fun mensajeGuardable(c: DatosChat, m: DatosMensaje, descartarReenviosDeCanal: Boolean = true): Decision {
        val chat = chatElegible(c)
        if (chat is Decision.Descartar) return chat
        return when {
            !c.seleccionadoPorUsuario -> Decision.Descartar("grupo no seleccionado por el usuario")
            !m.sePuedeGuardar -> Decision.Descartar("el mensaje no se puede guardar (can_be_saved = false)")
            m.esPublicacionDeCanal -> Decision.Descartar("publicación de canal")
            descartarReenviosDeCanal && m.reenviadoDesdeCanal -> Decision.Descartar("reenviado desde un canal")
            m.autodestructivo -> Decision.Descartar("mensaje autodestructivo: no se conserva")
            !m.tieneTexto -> Decision.Descartar("sin texto")
            else -> Decision.Admitir
        }
    }
}
