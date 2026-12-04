package arviko.motor

import arviko.motor.cumplimiento.DatosChat
import arviko.motor.cumplimiento.DatosMensaje
import arviko.motor.cumplimiento.Decision
import arviko.motor.cumplimiento.FiltroCumplimiento
import arviko.motor.cumplimiento.TipoChat
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

class FiltroCumplimientoTest {
    private val grupo = DatosChat(TipoChat.SUPERGRUPO, seleccionadoPorUsuario = true)
    private val ok = DatosMensaje(sePuedeGuardar = true)

    private fun motivo(d: Decision) = (d as Decision.Descartar).motivo

    @Test fun `grupo normal seleccionado y mensaje guardable se admite`() {
        assertIs<Decision.Admitir>(FiltroCumplimiento.mensajeGuardable(grupo, ok))
        assertIs<Decision.Admitir>(FiltroCumplimiento.chatElegible(DatosChat(TipoChat.GRUPO_BASICO)))
    }

    @Test fun `exclusiones de chat de la v1`() {
        assertEquals("no es un grupo", motivo(FiltroCumplimiento.chatElegible(DatosChat(TipoChat.PRIVADO))))
        assertEquals("es un canal", motivo(FiltroCumplimiento.chatElegible(grupo.copy(esCanal = true))))
        assertEquals("grupo vinculado a un canal", motivo(FiltroCumplimiento.chatElegible(grupo.copy(tieneChatVinculado = true))))
        assertEquals("grupo vinculado a un canal", motivo(FiltroCumplimiento.chatElegible(grupo.copy(idChatVinculado = -100123))))
        assertEquals("grupo de difusión", motivo(FiltroCumplimiento.chatElegible(grupo.copy(esGrupoDifusion = true))))
        assertEquals("grupo con contenido protegido", motivo(FiltroCumplimiento.chatElegible(grupo.copy(contenidoProtegido = true))))
    }

    @Test fun `linked_chat_id cero no excluye por si solo`() {
        assertIs<Decision.Admitir>(FiltroCumplimiento.chatElegible(grupo.copy(idChatVinculado = 0)))
    }

    @Test fun `exclusiones de mensaje`() {
        assertEquals("grupo no seleccionado por el usuario",
            motivo(FiltroCumplimiento.mensajeGuardable(grupo.copy(seleccionadoPorUsuario = false), ok)))
        assertEquals("el mensaje no se puede guardar (can_be_saved = false)",
            motivo(FiltroCumplimiento.mensajeGuardable(grupo, ok.copy(sePuedeGuardar = false))))
        assertEquals("publicación de canal", motivo(FiltroCumplimiento.mensajeGuardable(grupo, ok.copy(esPublicacionDeCanal = true))))
        assertEquals("reenviado desde un canal", motivo(FiltroCumplimiento.mensajeGuardable(grupo, ok.copy(reenviadoDesdeCanal = true))))
        assertEquals("mensaje autodestructivo: no se conserva", motivo(FiltroCumplimiento.mensajeGuardable(grupo, ok.copy(autodestructivo = true))))
    }

    @Test fun `reenvios de canal se pueden admitir si se decide lo contrario`() {
        assertIs<Decision.Admitir>(FiltroCumplimiento.mensajeGuardable(grupo, ok.copy(reenviadoDesdeCanal = true), descartarReenviosDeCanal = false))
    }
}
