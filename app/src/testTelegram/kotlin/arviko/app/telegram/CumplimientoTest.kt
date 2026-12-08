package arviko.app.telegram

import org.drinkless.tdlib.TdApi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Auditoría TG-2: el filtro de cumplimiento se aplica a los datos reales de TDLib. */
class CumplimientoTest {
    private fun chat(tipo: TdApi.ChatType, protegido: Boolean = false) = TdApi.Chat().apply {
        type = tipo; title = "Compraventa"; hasProtectedContent = protegido
    }
    private fun supergrupo(vinculado: Boolean = false, difusion: Boolean = false) = TdApi.Supergroup().apply {
        hasLinkedChat = vinculado; isBroadcastGroup = difusion
    }
    private fun mensaje(texto: String = "Vendo pollo 900 la libra", guardable: Boolean = true) = TdApi.Message().apply {
        canBeSaved = guardable
        content = TdApi.MessageText().apply { text = TdApi.FormattedText(texto, emptyArray()) }
    }
    private val sg = TdApi.ChatTypeSupergroup().apply { supergroupId = 1; isChannel = false }

    @Test fun grupoNormalSeLista() {
        assertTrue(Cumplimiento.chatElegible(chat(sg), supergrupo()))
        assertTrue(Cumplimiento.chatElegible(chat(TdApi.ChatTypeBasicGroup()), null))
    }

    @Test fun grupoConContenidoProtegidoNoSeLista() {
        assertFalse(Cumplimiento.chatElegible(chat(sg, protegido = true), supergrupo()))
        assertFalse(Cumplimiento.chatElegible(chat(TdApi.ChatTypeBasicGroup(), protegido = true), null))
    }

    @Test fun canalesYGruposVinculadosNoSeListan() {
        assertFalse(Cumplimiento.chatElegible(chat(TdApi.ChatTypeSupergroup().apply { isChannel = true }), supergrupo()))
        assertFalse(Cumplimiento.chatElegible(chat(sg), supergrupo(vinculado = true)))
        assertFalse(Cumplimiento.chatElegible(chat(sg), supergrupo(difusion = true)))
        assertFalse(Cumplimiento.chatElegible(chat(TdApi.ChatTypePrivate()), null))
    }

    @Test fun mensajesNoGuardablesSeDescartan() {
        val datos = Cumplimiento.datosChat(chat(sg), supergrupo())
        assertTrue(Cumplimiento.guardable(datos, mensaje()))
        assertFalse(Cumplimiento.guardable(datos, mensaje(guardable = false)))
        assertFalse(Cumplimiento.guardable(datos, mensaje().apply { selfDestructType = TdApi.MessageSelfDestructTypeTimer(30) }))
        assertFalse(Cumplimiento.guardable(datos, mensaje().apply { isChannelPost = true }))
        assertFalse(Cumplimiento.guardable(datos, mensaje().apply { forwardInfo = TdApi.MessageForwardInfo() }))
        assertFalse(Cumplimiento.guardable(datos, mensaje(texto = " ")))
    }

    @Test fun siElGrupoPasaASerProtegidoNoSeGuardaNada() {
        val datos = Cumplimiento.datosChat(chat(sg, protegido = true), supergrupo())
        assertEquals(true, datos.contenidoProtegido)
        assertFalse(Cumplimiento.guardable(datos, mensaje()))
    }
}
