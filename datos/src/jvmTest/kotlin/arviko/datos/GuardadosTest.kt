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
import kotlin.test.assertTrue

/** Favoritos y búsquedas guardadas (0.8), con anuncios ficticios. */
class GuardadosTest {
    private val hoy = LocalDate.of(2026, 12, 2)
    private lateinit var db: ArvikoDatabase
    private lateinit var dir: File

    @BeforeTest fun preparar() { db = BaseJvm.enMemoria(); dir = Files.createTempDirectory("arviko-guard").toFile() }
    @AfterTest fun cerrar() { db.close(); dir.deleteRecursively() }

    private fun servicio() = ServicioImportacion(db, hoy = { hoy }, ahora = { Instant.parse("2026-12-02T15:00:00Z") })
    private fun archivo(n: String, ms: List<M>) = Exportaciones.escribir(dir, n, Exportaciones.json("Grupo", ms, "private_supergroup", 7))

    @Test fun `un favorito sobrevive a Recalcular y se quita al tocarlo otra vez`() = runBlocking {
        servicio().importar(archivo("a.json", listOf(M(1, hoy, "Arroz 5 kg 3000 cup"), M(2, hoy, "Aceite 1 L 950 cup"))))
        val repo = RepositorioOfertas(db, arviko.motor.busqueda.InterpreteConsulta(hoy = { hoy }))
        val g = RepositorioGuardados(db, repo)
        val arroz = repo.buscar("arroz").filas.single()
        assertTrue(g.alternarFavorito(arroz))
        db.dao().marcarVersion(db.dao().mensajesParaRecalcular(Int.MAX_VALUE, 0, 10).map { it.id }, 1)
        servicio().recalcular()
        assertEquals(listOf("arroz"), g.favoritas().map { it.producto })
        assertEquals(false, g.alternarFavorito(g.favoritas().single()))
        assertEquals(0, g.favoritas().size)
    }

    @Test fun `una busqueda guardada cuenta lo publicado despues de la ultima vez`() = runBlocking {
        servicio().importar(archivo("a.json", listOf(M(1, hoy.minusDays(2), "Arroz 5 kg 3000 cup"))))
        val repo = RepositorioOfertas(db, arviko.motor.busqueda.InterpreteConsulta(hoy = { hoy }))
        // La búsqueda se guardó ayer a mediodía.
        val g = RepositorioGuardados(db, repo, ahora = { Instant.parse("2026-12-01T12:00:00Z") })
        g.guardarBusqueda("arroz")
        servicio().importar(archivo("b.json", listOf(M(1, hoy.minusDays(2), "Arroz 5 kg 3000 cup"), M(2, hoy, "Arroz 1 kg 650 cup"))))
        val i = arviko.motor.busqueda.InterpreteConsulta(hoy = { hoy })
        assertEquals(1, g.busquedasConNuevas(null, i).single().nuevas)
        val ahora = RepositorioGuardados(db, repo, ahora = { Instant.parse("2026-12-03T12:00:00Z") })
        ahora.marcarVista(ahora.busquedasConNuevas(null, i).single().busqueda.id)
        assertEquals(0, ahora.busquedasConNuevas(null, i).single().nuevas)
    }

    @Test fun `la alerta de una busqueda avisa una vez de lo nuevo`() = runBlocking {
        val hoy = LocalDate.of(2026, 12, 2)
        val repo = RepositorioOfertas(db, arviko.motor.busqueda.InterpreteConsulta(hoy = { hoy }))
        val i = arviko.motor.busqueda.InterpreteConsulta(hoy = { hoy })
        val ayer = RepositorioGuardados(db, repo, ahora = { Instant.parse("2026-12-01T12:00:00Z") })
        ayer.guardarBusqueda("arroz")
        val id = ayer.busquedasConNuevas(null, i).single().busqueda.id
        ayer.avisar(id, true)
        servicio().importar(archivo("c.json", listOf(M(1, hoy.minusDays(2), "Arroz 5 kg 3000 cup"), M(2, hoy, "Arroz 1 kg 650 cup"))))
        val luego = RepositorioGuardados(db, repo, ahora = { Instant.parse("2026-12-03T12:00:00Z") })
        assertEquals(1, luego.revisarAvisos(null, i).single().nuevas)
        // Ya avisada: no se repite.
        assertEquals(0, luego.revisarAvisos(null, i).size)
    }

    @Test fun `un favorito cuyo anuncio se borra o se agota queda como no disponible`() = runBlocking {
        servicio().importar(archivo("d.json", listOf(M(1, hoy, "Arroz 1 kg 650 cup"), M(2, hoy, "Aceite 1 l 950 cup"))))
        val repo = RepositorioOfertas(db, arviko.motor.busqueda.InterpreteConsulta(hoy = { hoy }))
        val g = RepositorioGuardados(db, repo)
        val todas = repo.buscar(arviko.motor.busqueda.InterpreteConsulta(hoy = { hoy }).interpretar("arroz")).filas +
            repo.buscar(arviko.motor.busqueda.InterpreteConsulta(hoy = { hoy }).interpretar("aceite")).filas
        todas.forEach { g.alternarFavorito(it) }
        assertEquals(0, g.noDisponibles().size)
        val arroz = todas.first { it.producto == "arroz" }
        val chat = db.dao().grupo(arroz.grupoId)!!.chatIdOrigen!!
        assertEquals(mapOf(chat to listOf(1L, 2L)), g.mensajesGuardados().mapValues { it.value.sorted() })
        assertEquals(1, servicio().reflejarBorrados(chat, listOf(1L)))
        assertEquals(mapOf(Triple(arroz.grupoId, 1L, arroz.indice) to "BORRADA"), g.noDisponibles())
        assertEquals(listOf("arroz"), g.favoritosPerdidos().map { it.producto })
    }

    @Test fun `avisa cuando un favorito se consigue mas barato`() = runBlocking {
        val db2 = db
        val s = ServicioImportacion(db2, hoy = { hoy })
        fun m(id: Long, seg: Long, t: String) = arviko.motor.importacion.MensajeExportado(id, seg, hoy, t, false)
        s.importarMensajes(1348000000, "Grupo", "public_supergroup", listOf(m(1, 1796200000, "Aceite 1 L 1000 cup")))
        val repo = RepositorioOfertas(db2, arviko.motor.busqueda.InterpreteConsulta(hoy = { hoy }))
        val g = RepositorioGuardados(db2, repo)
        g.alternarFavorito(repo.buscar("aceite").filas.single())
        s.importarMensajes(1348000000, "Grupo", "public_supergroup", listOf(m(2, 1796300000, "Aceite 1 L 900 cup"), m(3, 1796300001, "Aceite 1 L 995 cup")))
        val b = g.bajadasDeFavoritos(1796250000)
        assertEquals(listOf(90000L), b.map { it.oferta.precioCentimos })
        assertEquals(0, g.bajadasDeFavoritos(1796400000).size)
    }
}
