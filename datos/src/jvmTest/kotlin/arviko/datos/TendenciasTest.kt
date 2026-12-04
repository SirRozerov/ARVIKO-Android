package arviko.datos

import arviko.datos.Exportaciones.M
import kotlinx.coroutines.runBlocking
import java.io.File
import java.nio.file.Files
import java.time.Instant
import java.time.LocalDate
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Tasa de hoy y tendencias por ciudad (0.6), con anuncios ficticios. */
class TendenciasTest {
    private val hoy = LocalDate.of(2026, 12, 2)
    private lateinit var db: ArvikoDatabase
    private lateinit var dir: File

    @BeforeTest fun preparar() { db = BaseJvm.enMemoria(); dir = Files.createTempDirectory("arviko-tend").toFile() }
    @AfterTest fun cerrar() { db.close(); dir.deleteRecursively() }

    private fun importar(nombre: String, chat: Long, ms: List<M>) = runBlocking {
        ServicioImportacion(db, hoy = { hoy }, ahora = { Instant.parse("2026-12-02T15:00:00Z") })
            .importar(Exportaciones.escribir(dir, "$nombre.json", Exportaciones.json(nombre, ms, "private_supergroup", chat)))
    }

    @Test fun `la tasa de hoy sale solo de los grupos de la ciudad elegida`() = runBlocking {
        val colon = (0 until 5).map { M(it + 1L, hoy, "Vendo USD a ${980 + it}") } +
            (0 until 5).map { M(it + 10L, hoy.minusDays(1), "Vendo USD a ${960 + it}") }
        val r1 = importar("Ventas de Colón", 1, colon)
        val r2 = importar("Ventas de Cárdenas", 2, (0 until 5).map { M(it + 1L, hoy, "Vendo USD a ${1100 + it}") })
        db.dao().fijarCiudad(r1.grupoId, "Colón"); db.dao().fijarCiudad(r2.grupoId, "Cárdenas")
        val t = RepositorioTendencias(db)
        val usd = t.tasasHoy("Colón", hoy).first { it.divisa == "USD" }
        assertEquals(982.0, usd.venden!!.mediana); assertEquals(5, usd.venden!!.anuncios)
        assertEquals(962.0, usd.vendenAntes!!.mediana)
        assertNull(usd.compran)
        assertEquals(1102.0, t.tasasHoy("Cárdenas", hoy).first { it.divisa == "USD" }.venden!!.mediana)
        assertEquals(listOf("Cárdenas", "Colón"), t.ciudades())
    }

    @Test fun `la serie de un producto usa el precio por kg y la semana anterior`() = runBlocking {
        val ms = (0L until 14L).flatMap { d -> (0 until 3).map { k -> M(d * 10 + k + 1, hoy.minusDays(d), "Arroz 1 kg ${if (d < 7) 700 + k else 600 + k} cup") } }
        importar("Grupo", 3, ms)
        val s = RepositorioTendencias(db).serie("arroz", null, hoy)
        assertEquals("CUP por kg", s.unidad)
        assertEquals(701.0, s.semanaActual); assertEquals(601.0, s.semanaAnterior)
        assertEquals(7, s.puntos.size)
    }
}
