package arviko.datos

import kotlinx.coroutines.runBlocking
import java.io.File
import java.nio.file.Files
import kotlin.test.Test

/**
 * Banco de pruebas con las ofertas REALES del teléfono (no es una prueba automática: si no existe la
 * base, no hace nada). La base sale de una copia de seguridad con scripts/abrir-copia.py y vive en
 * ~/Descargas/ARVIKO/datos/, FUERA del repositorio. Se trabaja sobre una copia temporal: la original no
 * se toca. Recalcula con las reglas actuales del motor, lanza las búsquedas y escribe un informe en esa
 * misma carpeta (nunca en Git). Para lanzarlo:
 *   ARVIKO_REAL=1 gradle :datos:jvmTest --tests arviko.datos.BusquedasRealesTest --rerun
 */
class BusquedasRealesTest {
    private val carpeta = File(System.getProperty("user.home"), "Descargas/ARVIKO/datos")
    private val base = File(carpeta, "base-real.db")

    private val busquedas = listOf(
        "pollo", "muslo", "contramuslo", "pechuga", "picadillo", "aceite", "arroz", "frijoles", "azucar", "cafe", "leche",
        "huevos", "salchicha", "jamon", "queso", "mortadela", "pan", "harina", "espagueti", "pasta", "malta", "cerveza",
        "refresco", "detergente", "jabon", "champu", "pasta dental", "culeros", "toallas", "papel higienico",
        "play", "ps4", "televisor", "tv", "nevera", "lavadora", "split", "ventilador", "olla", "celular", "laptop",
        "cargador", "audifonos", "bicicleta", "moto", "planta electrica", "panel solar", "bateria", "zapatos", "ropa",
        "dolar", "euro", "mlc", "medicamentos", "paracetamol", "ibuprofeno",
        "iphone", "samsung", "redmi", "motorola", "telefono", "gorra", "motor", "freidora", "inversor", "ron",
    )

    @Test fun informe() = runBlocking {
        if (System.getenv("ARVIKO_REAL") != "1" || !base.isFile) return@runBlocking
        val tmp = Files.createTempDirectory("arviko-real").toFile()
        try {
            val copia = File(tmp, "base.db").also { base.copyTo(it) }
            val db = BaseJvm.abrir(copia)
            val servicio = ServicioImportacion(db)
            val inicio = System.nanoTime()
            val recalculadas = servicio.recalcular()
            val segRecalcular = (System.nanoTime() - inicio) / 1e9
            val repo = RepositorioOfertas(db)
            val extractor = arviko.motor.extraccion.ExtractorOfertas()
            val informe = StringBuilder()
            informe.appendLine("Informe de búsquedas con datos reales (${java.time.LocalDateTime.now().withNano(0)})")
            informe.appendLine("Recalculados $recalculadas anuncios en ${"%.1f".format(segRecalcular)} s con las reglas actuales.\n")
            for (q in busquedas) {
                val t0 = System.nanoTime()
                val r = repo.buscar(q, 25)
                val ms = (System.nanoTime() - t0) / 1_000_000
                informe.appendLine("== «$q»: ${r.total} ofertas, $ms ms")
                r.filas.take(25).forEach { f ->
                    val precio = f.precioCentimos?.let { "%.0f %s".format(it / 100.0, f.moneda ?: "?") } ?: "sin precio"
                    val seg = repo.textoDe(f)?.let { t -> extractor.extraer(arviko.motor.modelo.Publicacion("p", "g", null, t)).ofertas.getOrNull(f.indice)?.textoSegmento }
                    val cant = f.cantidadOriginal?.let { "%s %s".format(if (it % 1.0 == 0.0) it.toLong().toString() else it.toString(), f.unidadOriginal ?: "") } ?: "-"
                    val porUnidad = f.precioUnitario?.let { "%.0f/%s".format(it, f.unidadBase ?: "?") } ?: "-"
                    informe.appendLine("   ${f.producto}${f.descripcion?.let { " [$it]" } ?: ""} | $precio | $cant | $porUnidad | ${f.grupo.take(18)} | ${f.fechaDia?.let(java.time.LocalDate::ofEpochDay)} | ${seg?.take(110)}")
                }
            }
            db.close()
            File(carpeta, "informe-busquedas.txt").writeText(informe.toString())
            println("Informe en ${File(carpeta, "informe-busquedas.txt")}")
        } finally { tmp.deleteRecursively() }
    }
}
