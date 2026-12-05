package arviko.datos

import arviko.motor.importacion.MensajeExportado
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import java.io.File
import java.nio.file.Files
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * Primera lectura de Telegram simulada (sin teléfono ni red): 20 grupos × 2500 mensajes de 14 días,
 * guardados como lo hace la app (lotes de 300, dos grupos a la vez) y el ordenado final.
 * Mide solo la parte del teléfono (analizar y guardar); la descarga depende de la red.
 */
class RendimientoLecturaTelegramTest {
    private val productos = listOf("Arroz", "Pollo entero", "Aceite", "Frijoles negros", "Huevos", "Detergente", "Azúcar",
        "Picadillo", "Leche en polvo", "Café", "Spaghetti", "Puré de tomate", "Jabón", "Salchichas", "Harina")
    private val unidades = listOf("1 lb", "5 lb", "1 L", "1 kg", "x 30", "500 g", "caja")
    private val extras = listOf("Disponible", "Mensajería gratis en el Vedado", "Pago por transferencia", "Escribir al privado",
        "Hasta mañana", "🔥🔥 OFERTA 🔥🔥", "Llame al 5 2345678", "Precio fijo", "Envío a domicilio", "")

    private fun texto(r: Random): String = buildString {
        repeat(1 + r.nextInt(5)) {
            append(productos[r.nextInt(productos.size)]).append(' ').append(unidades[r.nextInt(unidades.size)])
                .append(" a ").append(100 + r.nextInt(30) * 50).append(" cup\n")
        }
        append(extras[r.nextInt(extras.size)])
    }

    @Test fun `20 grupos - primera lectura de 14 dias`() = runBlocking {
        val hoy = LocalDate.of(2026, 12, 4)
        val dir = Files.createTempDirectory("arviko-tg").toFile()
        try {
            val db = BaseJvm.abrir(File(dir, "arviko.db"))
            val servicio = ServicioImportacion(db, hoy = { hoy })
            val r = Random(7)
            // ~30 % de republicaciones (en los grupos reales se repite mucho el mismo anuncio).
            val grupos = (1..20).map { g ->
                val propios = List(1750) { texto(r) }
                g to (1..2500L).map { i ->
                    val fecha = hoy.minusDays((i * 14) / 2500)
                    MensajeExportado(i, fecha.atStartOfDay().toEpochSecond(ZoneOffset.UTC) + i % 86_400, fecha,
                        propios[r.nextInt(propios.size)], false)
                }
            }
            val opciones = OpcionesImportacion(diasMaximos = 60, posproceso = false)
            val semaforo = kotlinx.coroutines.sync.Semaphore(2)
            val t0 = System.nanoTime()
            grupos.map { (g, ms) ->
                async(kotlinx.coroutines.Dispatchers.Default) {
                    semaforo.acquire()
                    try { ms.chunked(300).forEach { servicio.importarMensajes(1000L + g, "Grupo $g", "public_supergroup", it, opciones) } }
                    finally { semaforo.release() }
                }
            }.awaitAll()
            val msGuardar = (System.nanoTime() - t0) / 1_000_000
            val t1 = System.nanoTime()
            servicio.posprocesar(OpcionesImportacion(diasMaximos = 60))
            val msOrdenar = (System.nanoTime() - t1) / 1_000_000
            println("RENDIMIENTO TELEGRAM: 50000 mensajes en 20 grupos; guardar = $msGuardar ms; ordenar = $msOrdenar ms; " +
                "base = ${File(dir, "arviko.db").length() / 1024} KB")
            // Umbral holgado: detecta regresiones graves, no es una promesa.
            assertTrue(msGuardar + msOrdenar < 300_000)
            db.close()
        } finally { dir.deleteRecursively() }
    }
}
