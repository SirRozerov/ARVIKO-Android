package arviko.datos

import arviko.datos.Exportaciones.M
import kotlinx.coroutines.runBlocking
import java.io.File
import java.nio.file.Files
import java.time.LocalDate
import kotlin.system.measureTimeMillis
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Importación de una exportación generada con 50 000 mensajes a una base en disco. */
class RendimientoImportacionTest {
    @Test fun `50000 mensajes - importar, reimportar y buscar`() = runBlocking {
        val hoy = LocalDate.of(2026, 12, 2)
        val dir = Files.createTempDirectory("arviko-rend").toFile()
        try {
            val productos = listOf("Arroz 1 lb a %d cup", "Pollo entero 5 lb x %d CUP", "Aceite 1 L %d cup, disponible",
                "Frijoles negros 1 lb %d cup", "Huevos x 30 a %d", "Detergente 1 kg %d cup", "Azucar 1 kg %d cup. Disponible.")
            val ms = (1..50_000L).map { i ->
                M(i, hoy.minusDays(i % 60), productos[(i % productos.size).toInt()].format(100 + (i * 7) % 3000), hora = (i % 24).toInt())
            }
            val archivo = Exportaciones.escribir(dir, "grande.json", Exportaciones.json("Grupo grande", ms))
            val db = BaseJvm.abrir(File(dir, "arviko.db"))
            val servicio = ServicioImportacion(db, hoy = { hoy })
            val repo = RepositorioOfertas(db, arviko.motor.busqueda.InterpreteConsulta(hoy = { hoy }))
            val rt = Runtime.getRuntime()
            System.gc()
            val memAntes = rt.totalMemory() - rt.freeMemory()
            val r: ResultadoImportacion
            val inicio = System.nanoTime()
            r = servicio.importar(archivo)
            val msImportar = (System.nanoTime() - inicio) / 1_000_000
            val memDespues = rt.totalMemory() - rt.freeMemory()
            val msReimportar = measureTimeMillis { servicio.importar(archivo) }
            var n = 0
            val msBuscar = measureTimeMillis { repeat(20) { n = repo.buscar("arroz hasta 500 cup").total } }
            val tamDb = File(dir, "arviko.db").length() / 1024
            println("RENDIMIENTO ROOM: archivo ${archivo.length() / 1024} KB; importar 50000 = $msImportar ms; " +
                "reimportar (mismo archivo) = $msReimportar ms; 20 búsquedas = $msBuscar ms; " +
                "base = $tamDb KB; memoria usada ≈ ${(memDespues - memAntes) / 1_048_576} MB; ofertas = ${r.ofertas}; " +
                "textos purgados = ${r.textosPurgados}; resultados arroz ≤ 500 = $n")
            // Los textos repetidos en el grupo se guardan una vez (esquema 8): 50 000 mensajes, menos textos distintos.
            val distintos = ms.map { it.texto }.distinct().size
            assertEquals(distintos, r.nuevos)
            assertTrue(r.ofertas >= distintos)
            assertTrue(n > 0)
            // Umbrales holgados para este ordenador: detectan regresiones graves, no son una promesa.
            assertTrue(msImportar < 240_000, "importar tardó $msImportar ms")
            db.close()
        } finally {
            dir.deleteRecursively()
        }
    }
}
