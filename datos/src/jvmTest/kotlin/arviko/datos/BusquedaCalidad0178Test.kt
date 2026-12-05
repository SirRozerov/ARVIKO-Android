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

/** Fallos de búsqueda de la 0.17.7: combos con frijoles, malta por caja y laptops sin moneda. */
class BusquedaCalidad0178Test {
    private val hoy = LocalDate.of(2026, 12, 2)
    private lateinit var db: ArvikoDatabase
    private lateinit var dir: File
    private lateinit var repo: RepositorioOfertas

    @BeforeTest fun preparar() = runBlocking {
        db = BaseJvm.enMemoria()
        dir = Files.createTempDirectory("arviko-calidad").toFile()
        val servicio = ServicioImportacion(db, hoy = { hoy }, ahora = { Instant.parse("2026-12-02T15:00:00Z") })
        repo = RepositorioOfertas(db, arviko.motor.busqueda.InterpreteConsulta(hoy = { hoy }))
        val textos = listOf(
            "Frijoles negros 1lb 280", "Frijol colorado x lb a 300", "Garbanzos y frijoles 1lb 300",
            "Combo: arroz, frijoles y aceite 3500",
            "Maltas a 230 cup", "Malta 240 o caja 5600", "Malta guajira caja 6000",
            "Laptop Dell i5 8GB 450", "Laptop HP 500 usd", "Laptop Lenovo 120000 cup", "Cargador 1500",
        )
        servicio.importar(Exportaciones.escribir(dir, "a.json",
            Exportaciones.json("La Tiendita", textos.mapIndexed { i, t -> M(i + 1L, hoy, t) }, "private_supergroup", 4242)))
        Unit
    }

    @AfterTest fun cerrar() { db.close(); dir.deleteRecursively() }

    @Test fun `frijoles trae tambien los combos, al final`() = runBlocking {
        val filas = repo.buscar("frijoles").filas
        assertEquals(listOf("frijoles negro", "frijoles colorado"), filas.filterNot { it.esCombo }.map { it.producto })
        assertEquals(2, filas.count { it.esCombo })
        assertTrue(filas.takeLast(2).all { it.esCombo }, "los combos no encabezan la lista")
    }

    @Test fun `malta - precio suelto antes que el de la caja, y la caja sola va al final`() = runBlocking {
        val filas = repo.buscar("malta").filas
        assertEquals(listOf(23000L, 24000L, 600000L), filas.map { it.precioCentimos })
        assertTrue(filas.last().avisos.contains(arviko.motor.extraccion.ExtractorOfertas.AVISO_POR_CAJA))
    }

    @Test fun `laptop sin moneda y barata se supone en USD, un cargador no`() = runBlocking {
        val laptops = repo.buscar("laptop").filas.associate { it.precioCentimos to (it.moneda to it.monedaSupuesta) }
        assertEquals("USD" to true, laptops[45000L])
        assertEquals("USD" to false, laptops[50000L])
        assertEquals("CUP" to false, laptops[12000000L])
        assertTrue(repo.buscar("cargador").filas.single().moneda != "USD")
    }
}
