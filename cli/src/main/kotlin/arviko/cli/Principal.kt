package arviko.cli

import arviko.datos.ArvikoDatabase
import arviko.datos.BaseJvm
import arviko.datos.FilaOferta
import arviko.datos.OpcionesImportacion
import arviko.datos.RepositorioOfertas
import arviko.datos.ServicioImportacion
import arviko.motor.importacion.ErrorImportacion
import arviko.motor.importacion.MotivoIgnorado
import kotlinx.coroutines.runBlocking
import java.io.File
import java.nio.file.Files
import java.nio.file.attribute.PosixFilePermissions
import java.time.LocalDate
import kotlin.system.exitProcess

private const val AYUDA = """ARVIKO — orden de línea para probar el motor con exportaciones de Telegram Desktop.

Uso: arviko <orden> [opciones]

  importar <result.json> [--grupo <id>] [--nombre "Nombre"] [--sin-borrados] [--dias 60]
  buscar "<consulta>"              p. ej. arviko buscar "arroz hasta 3000 cup"
                                  añade «sin medicamentos» para ocultarlos o «quien compra» para ver compras
  comparar <producto>             p. ej. arviko comparar arroz
  historial <producto>            precios guardados (incluye textos ya borrados)
  estadisticas                    cuántas ofertas reconoce el motor
  grupos                          grupos importados con su id
  moneda <id> <CUP|USD|ninguna>    moneda que se supone cuando un precio no la escribe (CUP por defecto)
  importaciones                   últimas importaciones
  borrar-grupo <id>               borra el grupo y TODO lo suyo
  retencion [días]                borra el texto de mensajes más antiguos (30 por defecto)
  recalcular [--todo]             reanaliza lo guardado con las reglas actuales, sin reimportar

Base de datos: ~/.local/share/arviko/arviko.db (o la variable ARVIKO_DB). No está cifrada.
No se conecta a Telegram ni envía nada a ningún sitio."""

fun main(args: Array<String>) {
    if (args.isEmpty() || args[0] in setOf("-h", "--help", "ayuda")) { println(AYUDA); return }
    val archivoDb = System.getenv("ARVIKO_DB")?.let(::File) ?: BaseJvm.rutaPorDefecto()
    prepararDirectorioPrivado(archivoDb.parentFile)
    val db = BaseJvm.abrir(archivoDb)
    val codigo = try {
        runBlocking { ejecutar(db, args.toList()) }
    } catch (e: ErrorImportacion) {
        System.err.println("No se pudo importar: ${e.message}"); 2
    } catch (e: IllegalArgumentException) {
        System.err.println(e.message); System.err.println("Escribe «arviko ayuda» para ver las órdenes."); 1
    } finally {
        db.close()
    }
    exitProcess(codigo)
}

private suspend fun ejecutar(db: ArvikoDatabase, a: List<String>): Int {
    val repo = RepositorioOfertas(db)
    val dao = db.dao()
    when (a[0]) {
        "importar" -> {
            val ruta = a.getOrNull(1) ?: throw IllegalArgumentException("Falta el archivo: arviko importar <result.json>")
            val archivo = File(ruta).absoluteFile
            if (dentroDeUnRepositorio(archivo))
                throw IllegalArgumentException("El archivo está dentro de un repositorio de código. Muévelo fuera (p. ej. ~/Descargas) para que tus mensajes nunca acaben en Git.")
            val opciones = OpcionesImportacion(
                grupoId = valor(a, "--grupo")?.toLongOrNull(),
                nombreGrupo = valor(a, "--nombre"),
                reflejarBorrados = "--sin-borrados" !in a,
                diasMaximos = valor(a, "--dias")?.toIntOrNull() ?: ServicioImportacion.DIAS_MAXIMOS_POR_DEFECTO,
            )
            println("Leyendo «${archivo.name}»…")
            val r = ServicioImportacion(db).importar(archivo, opciones)
            if (r.yaImportado) { println(r.avisos.joinToString("\n")); return 0 }
            println("Grupo: ${r.grupo} (id ${r.grupoId})")
            println("Mensajes leídos: ${r.leidos} · nuevos: ${r.nuevos} · editados: ${r.actualizados} · sin cambios: ${r.sinCambios} · borrados: ${r.borrados}")
            println("Ignorados: " + if (r.ignorados.isEmpty()) "ninguno" else r.ignorados.entries.joinToString(", ") { "${it.value} ${nombre(it.key)}" })
            println("Ofertas extraídas: ${r.ofertas} · grupos de duplicados: ${r.clustersDuplicados}")
            if (r.antiguos + r.borradosPorAntiguedad > 0)
                println("Más antiguos que ${opciones.diasMaximos} días: ${r.antiguos} no guardados, ${r.borradosPorAntiguedad} borrados")
            if (r.avisos.isNotEmpty()) println("Avisos (${r.avisos.size}): " + r.avisos.take(5).joinToString("; ") + if (r.avisos.size > 5) "…" else "")
        }
        "buscar" -> {
            val consulta = a.drop(1).joinToString(" ").ifBlank { throw IllegalArgumentException("Falta la consulta: arviko buscar \"arroz\"") }
            val r = repo.buscar(consulta, limite = 20)
            r.mensajes.forEach { println("· $it") }
            if (r.filas.any { it.esMedicamento })
                println("⚠ Hay medicamentos en los resultados. Venderlos sin control puede ser ilegal: comprueba receta, origen y caducidad. Para ocultarlos añade «sin medicamentos» a la búsqueda.")
            println("${r.total} oferta(s)${if (r.total > r.filas.size) ", se muestran ${r.filas.size}" else ""}:")
            r.filas.forEach { f ->
                val veces = r.vecesPublicado[f.ofertaId] ?: 1
                println(linea(f) + (if (veces > 1) " · publicado $veces veces" else ""))
                RepositorioOfertas.enlaceTelegram(f)?.let { println("      contactar: $it") }
            }
        }
        "comparar" -> {
            val producto = a.drop(1).joinToString(" ").ifBlank { throw IllegalArgumentException("Falta el producto: arviko comparar arroz") }
            val c = repo.comparar(producto)
            if (c.grupos.isEmpty()) println("No hay ofertas comparables de «$producto».")
            c.grupos.forEach { g ->
                println("[${g.moneda} por ${g.unidadBase}]")
                g.filas.take(10).forEach { println(linea(it)) }
            }
            if (c.noComparables.isNotEmpty()) println("${c.noComparables.size} oferta(s) sin precio, moneda o cantidad: no comparables.")
        }
        "historial" -> {
            val producto = a.drop(1).joinToString(" ")
            repo.historial(producto).forEach { println(linea(it)) }
        }
        "estadisticas" -> {
            val r = dao.recuento()
            fun pct(n: Int) = if (r.ofertas == 0) "—" else "${n * 100 / r.ofertas} %"
            println("Grupos: ${r.grupos} · mensajes: ${r.mensajes} (con texto: ${r.mensajesConTexto}) · productos distintos: ${r.productos}")
            println("Ofertas: ${r.ofertas}")
            println("  producto reconocido: ${r.reconocidas} (${pct(r.reconocidas)})")
            println("  con precio: ${r.conPrecio} (${pct(r.conPrecio)}) · con moneda: ${r.conMoneda} (${pct(r.conMoneda)}) · con cantidad: ${r.conCantidad} (${pct(r.conCantidad)})")
            println("  medicamentos: ${r.medicamentos} (${pct(r.medicamentos)}), de ellos controlados: ${r.controlados}")
            println("  divisas: ${r.divisas} · anuncios de compra (no se muestran por defecto): ${r.compras}")
            println("  con moneda supuesta (no escrita): ${r.monedaSupuesta} (${pct(r.monedaSupuesta)})")
            println("  precios dudosos (muy por debajo de lo habitual): ${r.preciosDudosos} (${pct(r.preciosDudosos)})")
            println("Anuncios distintos (sin republicaciones): ${r.anunciosDistintos}")
        }
        "grupos" -> dao.grupos().forEach {
            println("${it.id}\t${it.nombre}\t${it.tipoOrigen}\tmoneda por defecto: ${it.monedaPorDefecto ?: "ninguna"}${it.excluidoMotivo?.let { m -> "\t(excluido: $m)" } ?: ""}")
        }
        "moneda" -> {
            val id = a.getOrNull(1)?.toLongOrNull() ?: throw IllegalArgumentException("Uso: arviko moneda <id-grupo> <CUP|USD|MLC|EUR|ninguna>")
            val m = a.getOrNull(2)?.uppercase()?.takeIf { it != "NINGUNA" }
            if (m != null && m !in setOf("CUP", "USD", "MLC", "EUR")) throw IllegalArgumentException("Moneda no válida: $m")
            dao.grupo(id) ?: throw IllegalArgumentException("No existe el grupo $id.")
            dao.fijarMonedaPorDefecto(id, m)
            println("Moneda por defecto del grupo $id: ${m ?: "ninguna"}. Ofertas actualizadas: ${dao.cambiarMonedaSupuesta(id, m)}")
        }
        "importaciones" -> dao.ultimasImportaciones(20).forEach {
            println("${java.time.Instant.ofEpochSecond(it.importadaEn)}\tgrupo ${it.grupoId}\t${it.nombreArchivo}\t${it.nuevos} nuevos, ${it.actualizados} editados, ${it.borrados} borrados")
        }
        "borrar-grupo" -> {
            val id = a.getOrNull(1)?.toLongOrNull() ?: throw IllegalArgumentException("Indica el id: arviko borrar-grupo <id> (ver «arviko grupos»)")
            val g = dao.grupo(id) ?: throw IllegalArgumentException("No existe el grupo $id.")
            dao.borrarGrupo(id)
            println("Borrado el grupo «${g.nombre}» con todos sus mensajes, ofertas e importaciones.")
        }
        "retencion" -> {
            val dias = a.getOrNull(1)?.toIntOrNull() ?: 30
            println("Texto borrado de ${ServicioImportacion(db).aplicarRetencion(dias)} mensaje(s) anteriores a ${LocalDate.now().minusDays(dias.toLong())}. Los precios se conservan.")
        }
        "recalcular" -> {
            val todos = "--todo" in a
            val n = ServicioImportacion(db).recalcular(todos) { h, t -> if (h == t || h % 2000 == 0) System.err.println("  $h / $t") }
            println(if (n == 0) "No había nada que recalcular." else "Reanalizados $n mensaje(s) con las reglas actuales.")
        }
        else -> throw IllegalArgumentException("Orden desconocida: «${a[0]}».")
    }
    return 0
}

private val ES = java.util.Locale.forLanguageTag("es-ES")

private fun linea(f: FilaOferta): String {
    val moneda = when {
        f.moneda == null -> "(moneda ?)"
        f.monedaSupuesta -> "${f.moneda} (supuesto)"
        else -> f.moneda
    }
    val precio = f.precioCentimos?.let { String.format(ES, "%,.2f", it / 100.0) + " " + moneda } ?: "sin precio"
    val cantidad = f.cantidadOriginal?.let { "${String.format(ES, "%.3f", it).trimEnd('0').trimEnd(',', '.')} ${f.unidadOriginal}" } ?: ""
    val unitario = f.precioUnitario?.let { " · ${String.format(ES, "%,.2f", it)}/${f.unidadBase}" } ?: ""
    val fecha = f.fechaDia?.let { LocalDate.ofEpochDay(it).toString() } ?: "sin fecha"
    val dispo = if (f.disponibilidad == "NO_DISPONIBLE") " · AGOTADO" else ""
    val repetida = (if (f.tipo == "COMPRA") " · (busca comprar)" else "") +
        (if (f.precioDudoso) " · ⚠ precio dudoso (muy por debajo de lo habitual)" else "")
    val medicamento = when {
        f.medicamentoControlado -> " · ⚠ MEDICAMENTO CONTROLADO"
        f.esMedicamento -> " · ⚠ medicamento"
        else -> ""
    }
    return "  ${f.producto} · $precio${if (cantidad.isNotEmpty()) " · $cantidad" else ""}$unitario · ${f.grupo} · $fecha$dispo$repetida$medicamento"
}

private fun nombre(m: MotivoIgnorado) = when (m) {
    MotivoIgnorado.SERVICIO -> "de servicio"
    MotivoIgnorado.SIN_TEXTO -> "sin texto"
    MotivoIgnorado.REENVIADO -> "reenviados"
    MotivoIgnorado.ID_REPETIDO -> "repetidos"
    MotivoIgnorado.DEMASIADO_LARGO -> "demasiado largos"
}

private fun valor(a: List<String>, opcion: String): String? = a.indexOf(opcion).takeIf { it >= 0 }?.let { a.getOrNull(it + 1) }

/** ¿Está el archivo dentro de un repositorio git? (para que nadie suba sus exportaciones por error) */
private fun dentroDeUnRepositorio(f: File): Boolean = generateSequence(f.parentFile) { it.parentFile }.any { File(it, ".git").exists() }

private fun prepararDirectorioPrivado(dir: File) {
    if (!dir.exists()) dir.mkdirs()
    runCatching { Files.setPosixFilePermissions(dir.toPath(), PosixFilePermissions.fromString("rwx------")) }
}
