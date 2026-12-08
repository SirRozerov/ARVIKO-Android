package arviko.app.telegram

import arviko.motor.cumplimiento.DatosChat
import arviko.motor.cumplimiento.DatosMensaje
import arviko.motor.cumplimiento.Decision
import arviko.motor.cumplimiento.FiltroCumplimiento
import arviko.motor.cumplimiento.TipoChat
import org.drinkless.tdlib.TdApi

/**
 * Puente entre TDLib y [FiltroCumplimiento] (reglas de los términos de la API de Telegram):
 * no se listan grupos con contenido protegido, canales ni grupos vinculados a canales, y no se
 * guardan mensajes que Telegram marca como no guardables, autodestructivos o reenviados.
 */
object Cumplimiento {
    fun datosChat(chat: TdApi.Chat, sg: TdApi.Supergroup?): DatosChat = when (val t = chat.type) {
        is TdApi.ChatTypeBasicGroup -> DatosChat(TipoChat.GRUPO_BASICO, contenidoProtegido = chat.hasProtectedContent)
        is TdApi.ChatTypeSupergroup -> DatosChat(
            TipoChat.SUPERGRUPO,
            esCanal = t.isChannel,
            tieneChatVinculado = sg?.hasLinkedChat == true,
            esGrupoDifusion = sg?.isBroadcastGroup == true,
            contenidoProtegido = chat.hasProtectedContent,
        )
        is TdApi.ChatTypeSecret -> DatosChat(TipoChat.SECRETO)
        else -> DatosChat(TipoChat.PRIVADO)
    }

    fun datosMensaje(m: TdApi.Message): DatosMensaje = DatosMensaje(
        sePuedeGuardar = m.canBeSaved,
        esPublicacionDeCanal = m.isChannelPost,
        reenviadoDesdeCanal = m.forwardInfo?.origin is TdApi.MessageOriginChannel,
        autodestructivo = m.selfDestructType != null,
        tieneTexto = ClienteTelegram.texto(m).isNotBlank(),
    )

    fun chatElegible(chat: TdApi.Chat, sg: TdApi.Supergroup?): Boolean =
        FiltroCumplimiento.chatElegible(datosChat(chat, sg)) is Decision.Admitir

    /**
     * ¿Se puede guardar este mensaje de un grupo elegido por el usuario? Además de las reglas del filtro,
     * se descartan TODOS los reenvíos (regla del proyecto, no solo los de canales).
     */
    fun guardable(chat: DatosChat, m: TdApi.Message): Boolean =
        m.forwardInfo == null &&
            FiltroCumplimiento.mensajeGuardable(chat.copy(seleccionadoPorUsuario = true), datosMensaje(m)) is Decision.Admitir
}
