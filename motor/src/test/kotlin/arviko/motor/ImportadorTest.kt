package arviko.motor

import arviko.motor.busqueda.MotorBusqueda
import arviko.motor.importacion.ErrorImportacion
import arviko.motor.importacion.ImportadorTelegramDesktop
import arviko.motor.importacion.Json
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Exportaciones ficticias copiadas de Buscador-Colón/pruebas (sin datos reales). */
class ImportadorTest {
    private fun recurso(nombre: String) =
        requireNotNull(javaClass.getResource("/exportaciones/$nombre")) { "falta $nombre" }.readText()

    @Test fun `importa el servy - ignora servicio, vacios y reenviados, y une tramos`() {
        val r = ImportadorTelegramDesktop.importar(recurso("ejemplo_a.json"))
        assertEquals("Ofertas de Colón", r.grupo)
        // Cambio aprobado (etapa Room): el 105 trae «forwarded_from» y se descarta como reenvío.
        assertEquals(listOf("tg:101", "tg:102", "tg:106"), r.publicaciones.map { it.id })
        assertEquals(3, r.ignorados)
        assertEquals("ACEITE de soya 1 litro — 950 CUP. Hay existencia.", r.publicaciones[1].texto)
        assertFalse(r.publicaciones.any { "VendedorTres" in it.texto }, "la mención no debe importarse")
        assertEquals(LocalDate.of(2026, 11, 20), r.publicaciones[0].fecha)
    }

    @Test fun `quita menciones telefonos y enlaces de las entidades`() {
        val j = """{"name":"G","type":"private_supergroup","id":77,"messages":[{"id":1,"type":"message","date":"2026-11-20T10:00:00",
            "text_entities":[{"type":"plain","text":"Arroz 1 lb 120 cup "},{"type":"mention","text":"@VendedorTres"},
            {"type":"phone","text":"53123456"},{"type":"text_link","text":"aqui"}]}]}"""
        val t = ImportadorTelegramDesktop.importar(j).publicaciones.single().texto
        assertEquals("Arroz 1 lb 120 cup", t)
    }

    @Test fun `no conserva identidades de participantes`() {
        val r = ImportadorTelegramDesktop.importar(recurso("ejemplo_b.json"))
        assertTrue(r.publicaciones.none { "Vendedor" in it.texto || "user" in it.texto })
        assertEquals(3, r.publicaciones.size)
    }

    @Test fun `lo importado se puede buscar`() {
        val motor = MotorBusqueda()
        ImportadorTelegramDesktop.importar(recurso("ejemplo_a.json")).publicaciones.forEach(motor::indexar)
        assertEquals(listOf(950.0), motor.buscar("aceite").ofertas.map { it.oferta.precio?.valor })
    }

    @Test fun `errores claros con archivos rotos`() {
        assertTrue(assertFailsWith<ErrorImportacion> { ImportadorTelegramDesktop.importar(recurso("roto_sin_messages.json")) }.message!!.contains("messages"))
        assertTrue(assertFailsWith<ErrorImportacion> { ImportadorTelegramDesktop.importar(recurso("vacio.json")) }.message!!.contains("vacío"))
        // json_invalido.json no trae «type»: se rechaza por eso antes de llegar al corte.
        assertTrue(assertFailsWith<ErrorImportacion> { ImportadorTelegramDesktop.importar(recurso("json_invalido.json")) }.message!!.contains("tipo de chat"))
        val cortado = """{"name":"G","type":"private_group","messages":[{"id":1,"type":"message","date":"2026-11-20","text":"Arroz 1"""
        assertTrue(assertFailsWith<ErrorImportacion> { ImportadorTelegramDesktop.importar(cortado) }.message!!.contains("JSON"))
        assertFailsWith<ErrorImportacion> { ImportadorTelegramDesktop.importar("[1,2,3]") }
    }

    @Test fun `rechaza exportaciones de canales`() {
        val canal = """{"name":"Canal","type":"public_channel","messages":[{"id":1,"type":"message","date":"2026-11-20","text":"Arroz 100 cup"}]}"""
        assertTrue(assertFailsWith<ErrorImportacion> { ImportadorTelegramDesktop.importar(canal) }.message!!.contains("canal"))
    }

    @Test fun `fecha imposible no se inventa y se usa unixtime si existe`() {
        val j = """{"name":"G","type":"private_group","messages":[
            {"id":1,"type":"message","date":"2026-13-40T00:00:00","text":"Arroz 100 cup"},
            {"id":2,"type":"message","date":"basura","date_unixtime":"1795132800","text":"Arroz 110 cup"}]}"""
        val r = ImportadorTelegramDesktop.importar(j)
        assertEquals(listOf(null, LocalDate.of(2026, 11, 20)), r.publicaciones.map { it.fecha })
        assertTrue(r.avisos.any { "sin fecha" in it })
    }

    @Test fun `la huella identifica el mismo archivo`() {
        val a = ImportadorTelegramDesktop.importar(recurso("ejemplo_a.json"))
        val b = ImportadorTelegramDesktop.importar(recurso("ejemplo_a.json"), nombreManual = "Otro nombre")
        assertEquals(a.huellaArchivo, b.huellaArchivo)
        assertEquals("Otro nombre", b.grupo)
    }

    @Test fun `lector JSON - escapes, unicode y profundidad`() {
        assertEquals(mapOf("a" to listOf(1.0, true, null, "x\"é\n")), Json.leer("""{"a":[1,true,null,"x\"é\n"]}"""))
        assertFailsWith<Exception> { Json.leer("[".repeat(100) + "]".repeat(100)) }
        assertFailsWith<Exception> { Json.leer("""{"a":1} extra""") }
    }
}
