package arviko.motor

import arviko.motor.extraccion.ExtractorOfertas
import arviko.motor.importacion.ErrorImportacion
import arviko.motor.importacion.ImportadorTelegramDesktop
import arviko.motor.importacion.MensajeExportado
import arviko.motor.importacion.MotivoIgnorado
import arviko.motor.modelo.Publicacion
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Lo que el motor tiene que entregar a la base de datos (etapa Room). */
class MotorParaDatosTest {
    private val ex = ExtractorOfertas()
    private val hoy = LocalDate.of(2026, 12, 2)
    private fun o(t: String, fecha: LocalDate? = hoy) = ex.extraer(Publicacion("p", "g", fecha, t)).ofertas.single()

    @Test fun `producto base, variante y combo por separado`() {
        val a = o("Arroz 5 kg importado 3000 cup")
        assertEquals(Triple("arroz importado", "arroz", "importado"), Triple(a.producto, a.productoBase, a.variante))
        val f = o("Frijoles negros 1 lb 250 cup")
        assertEquals("frijoles" to "negro", f.productoBase to f.variante)
        val p = o("Arroz 5 kg 3000 cup")
        assertEquals("arroz" to null, p.productoBase to p.variante)
        val c = o("Arroz, frijoles y azúcar: 3000 cup el combo")
        assertTrue(c.esCombo); assertNull(c.variante)
        assertEquals(false, a.esCombo)
    }

    @Test fun `vigencia - solo la fecha que sigue a hasta`() {
        val r = o("Aceite 1 L 950 cup, oferta hasta el 5/12")
        assertEquals(LocalDate.of(2026, 12, 5), r.vigenteHasta); assertEquals(false, r.fechaAmbigua)
        assertEquals(LocalDate.of(2026, 12, 3), o("Pollo 2500 cup hasta mañana").vigenteHasta)
        val dia = o("Arroz 3000 cup, disponible hasta el 15")
        assertEquals(LocalDate.of(2026, 12, 15), dia.vigenteHasta); assertTrue(dia.fechaAmbigua)
        assertNull(o("Aceite 1 L 950 cup, entrega el 5/12").vigenteHasta, "una fecha sin «hasta» no es vigencia")
        assertNull(o("Arroz hasta 3000 cup").vigenteHasta)
        assertNull(o("Aceite hasta el 5/12 950 cup", fecha = null).vigenteHasta, "sin fecha de publicación no se deduce")
    }

    // --- Importador en flujo --------------------------------------------------------
    private fun leer(json: String): Pair<List<MensajeExportado>, arviko.motor.importacion.ResumenLectura> {
        val ms = mutableListOf<MensajeExportado>()
        val r = ImportadorTelegramDesktop.leer(json.byteInputStream()) { _, m -> ms += m }
        return ms to r
    }

    @Test fun `solo se aceptan tipos de grupo`() {
        for (tipo in listOf("personal_chat", "bot_chat", "saved_messages", "public_channel", "private_channel")) {
            val j = """{"name":"X","type":"$tipo","id":1,"messages":[{"id":1,"type":"message","date":"2026-11-20","text":"Arroz 100 cup"}]}"""
            assertFailsWith<ErrorImportacion>(tipo) { leer(j) }
        }
        for (tipo in ImportadorTelegramDesktop.TIPOS_GRUPO) {
            val j = """{"name":"X","type":"$tipo","id":1,"messages":[{"id":1,"type":"message","date":"2026-11-20","text":"Arroz 100 cup"}]}"""
            assertEquals(1, leer(j).second.aceptados, tipo)
        }
        val sinTipo = """{"name":"X","messages":[{"id":1,"type":"message","date":"2026-11-20","text":"Arroz 100 cup"}]}"""
        assertTrue(assertFailsWith<ErrorImportacion> { leer(sinTipo) }.message!!.contains("tipo de chat"))
    }

    @Test fun `cabecera, rango, editados, reenviados y motivos de ignorado`() {
        val j = """{"name":"Grupo A","type":"private_supergroup","id":4242,"messages":[
          {"id":1,"type":"message","date":"2026-11-20T10:00:00","date_unixtime":"1795168800","text":"Arroz 100 cup"},
          {"id":2,"type":"message","date":"2026-11-21T10:00:00","date_unixtime":"1795255200","edited":"2026-11-21T11:00:00","text":"Pollo 2000 cup"},
          {"id":3,"type":"message","date":"2026-11-21T12:00:00","date_unixtime":"1795262400","forwarded_from":"Alguien","text":"Aceite 900 cup"},
          {"id":4,"type":"service","date":"2026-11-21T12:00:00","action":"join_group_by_link"},
          {"id":5,"type":"message","date":"2026-11-22T12:00:00","date_unixtime":"1795348800","text":""},
          {"id":1,"type":"message","date":"2026-11-22T12:00:00","date_unixtime":"1795348800","text":"repetido"}]}"""
        val (ms, r) = leer(j)
        assertEquals("Grupo A", r.cabecera.nombre); assertEquals(4242L, r.cabecera.chatId)
        assertEquals(listOf(1L, 2L), ms.map { it.idOrigen })
        assertEquals(listOf(false, true), ms.map { it.editado })
        assertEquals(mapOf(MotivoIgnorado.REENVIADO to 1, MotivoIgnorado.SERVICIO to 1, MotivoIgnorado.SIN_TEXTO to 1, MotivoIgnorado.ID_REPETIDO to 1), r.ignorados)
        assertEquals(6, r.leidos); assertEquals(2, r.aceptados)
        assertEquals(1795168800L to 1795255200L, r.desdeUtc to r.hastaUtc)
    }

    @Test fun `la huella del flujo es la de los bytes`() {
        val j = """{"name":"G","type":"private_group","messages":[{"id":1,"type":"message","date":"2026-11-20","text":"Arroz 100 cup"}]}"""
        assertEquals(ImportadorTelegramDesktop.huella(j), leer(j).second.huellaArchivo)
    }

    @Test fun `exportacion cortada o con contenido extra se rechaza`() {
        val base = """{"name":"G","type":"private_group","messages":[{"id":1,"type":"message","date":"2026-11-20","text":"Arroz 100 cup"}]}"""
        assertFailsWith<ErrorImportacion> { leer(base.dropLast(3)) }
        assertFailsWith<ErrorImportacion> { leer("$base basura") }
        assertFailsWith<ErrorImportacion> { leer("<html><body>export</body></html>") }
    }

    @Test fun `mensaje demasiado largo se ignora`() {
        val largo = "a".repeat(ImportadorTelegramDesktop.MAX_TEXTO_MENSAJE + 1)
        val j = """{"name":"G","type":"private_group","messages":[{"id":1,"type":"message","date":"2026-11-20","text":"$largo"},
            {"id":2,"type":"message","date":"2026-11-20","text":"Arroz 100 cup"}]}"""
        val (ms, r) = leer(j)
        assertEquals(listOf(2L), ms.map { it.idOrigen }); assertEquals(1, r.ignorados[MotivoIgnorado.DEMASIADO_LARGO])
    }

    @Test fun `BOM y saltos de linea CRLF`() {
        val j = "﻿{\r\n\"name\":\"G\",\r\n\"type\":\"private_group\",\r\n\"messages\":[{\"id\":1,\"type\":\"message\",\"date\":\"2026-11-20\",\"text\":\"Arroz 100 cup\"}]\r\n}\r\n"
        assertEquals(1, leer(j).second.aceptados)
    }
}
