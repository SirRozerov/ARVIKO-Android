package arviko.datos

import arviko.datos.Exportaciones.M
import arviko.motor.importacion.ErrorImportacion
import arviko.motor.importacion.MotivoIgnorado
import kotlinx.coroutines.runBlocking
import java.io.File
import java.nio.file.Files
import java.time.Instant
import java.time.LocalDate
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DatosTest {
    private val hoy = LocalDate.of(2026, 12, 2)
    private lateinit var db: ArvikoDatabase
    private lateinit var dir: File
    private lateinit var servicio: ServicioImportacion
    private lateinit var repo: RepositorioOfertas

    @BeforeTest fun preparar() {
        db = BaseJvm.enMemoria()
        dir = Files.createTempDirectory("arviko-prueba").toFile()
        servicio = ServicioImportacion(db, hoy = { hoy }, ahora = { Instant.parse("2026-12-02T15:00:00Z") })
        repo = RepositorioOfertas(db, arviko.motor.busqueda.InterpreteConsulta(hoy = { hoy }))
    }

    @AfterTest fun cerrar() { db.close(); dir.deleteRecursively() }

    private fun archivo(nombre: String, ms: List<M>, tipo: String? = "private_supergroup", chatId: Long? = 4242, grupo: String = "La Tiendita de Colón") =
        Exportaciones.escribir(dir, nombre, Exportaciones.json(grupo, ms, tipo, chatId))

    private val base = listOf(
        M(1, hoy.minusDays(1), "Vendo pollo entero 5 lb a 2500 cup"),
        M(2, hoy.minusDays(1), "Arroz 5 kg importado 3000 cup, disponible"),
        M(3, hoy, "• Arroz 1 lb 120 cup\n• Aceite 1 L 950 cup"),
        M(4, hoy, "No hay pollo hoy, se acabó"),
        M(5, hoy, "Aceite 1 L 900 cup", reenviado = true),
        M(6, hoy, "", tipo = "service"),
        M(7, hoy, "Pechuga 2 kg x 3600 cup, llamar al 53123456 o @pepe_ventas"),
    )

    // --- Esquema ------------------------------------------------------------------
    @Test fun `el esquema exportado existe y la base abre`() = runBlocking {
        assertTrue(File("schemas/arviko.datos.ArvikoDatabase/1.json").isFile)
        assertEquals(0, db.dao().recuento().ofertas)
    }

    // --- Importación ----------------------------------------------------------------
    @Test fun `importa, ignora reenvios y servicios y extrae ofertas`() = runBlocking {
        val r = servicio.importar(archivo("a.json", base))
        assertEquals(false, r.yaImportado)
        assertEquals(7, r.leidos); assertEquals(5, r.nuevos)
        assertEquals(mapOf(MotivoIgnorado.REENVIADO to 1, MotivoIgnorado.SERVICIO to 1), r.ignorados)
        assertEquals(6, r.ofertas) // el mensaje 3 trae 2 productos
        val rec = db.dao().recuento()
        assertEquals(1, rec.grupos); assertEquals(5, rec.mensajes); assertEquals(6, rec.ofertas)
    }

    @Test fun `recalcular reanaliza lo guardado con las reglas nuevas y da lo mismo que importar`() = runBlocking {
        servicio.importar(archivo("a.json", base))
        val antes = repo.buscar(arviko.motor.busqueda.InterpreteConsulta(hoy = { hoy }).interpretar("arroz"), 50).filas.map { it.producto to it.precioCentimos }.toSet()
        assertEquals(0, servicio.pendientesDeRecalcular())
        // Simula mensajes analizados con una versión anterior del motor.
        val ids = db.dao().mensajesParaRecalcular(Int.MAX_VALUE, 0, 100).map { it.id }
        db.dao().marcarVersion(ids, 1)
        assertEquals(ids.size, servicio.pendientesDeRecalcular())
        var ultimo = 0 to 0
        assertEquals(ids.size, servicio.recalcular { h, t -> ultimo = h to t })
        assertEquals(ids.size to ids.size, ultimo)
        assertEquals(0, servicio.pendientesDeRecalcular())
        assertEquals(6, db.dao().recuento().ofertas)
        val despues = repo.buscar(arviko.motor.busqueda.InterpreteConsulta(hoy = { hoy }).interpretar("arroz"), 50).filas.map { it.producto to it.precioCentimos }.toSet()
        assertEquals(antes, despues)
    }

    @Test fun `detalles del anuncio se guardan y filtran por domicilio y grupo`() = runBlocking {
        servicio.importar(archivo("a.json", listOf(
            M(1, hoy, "Arroz 5 kg 3000 cup. Domicilio gratis, no se acepta transferencia"),
            M(2, hoy, "Arroz 1 kg 650 cup"),
        )))
        val i = arviko.motor.busqueda.InterpreteConsulta(hoy = { hoy })
        val todas = repo.buscar(i.interpretar("arroz"), 50)
        assertEquals(2, todas.filas.size)
        val conDomicilio = repo.buscar(i.interpretar("arroz"), 50, soloDomicilio = true).filas
        assertEquals(listOf(300000L), conDomicilio.map { it.precioCentimos })
        assertEquals(listOf("Domicilio gratis", "Solo efectivo"),
            arviko.motor.reglas.DetectorDetalles.decodificar(conDomicilio.single().detalles).map { it.texto })
        assertEquals(0, repo.buscar(i.interpretar("arroz"), 50, grupoId = 999).filas.size)
        assertEquals("arroz 5 kg 3000 cup", repo.textoDe(conDomicilio.single())?.substringBefore('\n')?.trim())
    }

    @Test fun `una palabra suelta muestra la linea del catalogo que la contiene, no la primera`() = runBlocking {
        servicio.importar(archivo("a.json", listOf(M(1, hoy, """se vende
jabas de 10 culeros de niño 1ra 2da 3ra 4rta en 210
paquetes de culeros de 6ta etapa el paquete 5500
tratamiento skala de 1kg para risos 5000
crema peinadora oro liquido de miel 3000
gel de baño 800
desodorante natural 1000"""))))
        val i = arviko.motor.busqueda.InterpreteConsulta(hoy = { hoy })
        val r = repo.buscar(i.interpretar("miel"), 50).filas
        assertEquals(listOf(300000L), r.map { it.precioCentimos })
        // Lo que no está en ninguna línea de oferta («se vende») no deja el anuncio sin resultado.
        assertEquals(true, repo.buscar(i.interpretar("vende"), 50).filas.isNotEmpty())
    }

    @Test fun `pollo encuentra tambien muslo y pechuga de pollo pero no la sazon ni combos`() = runBlocking {
        servicio.importar(archivo("a.json", listOf(
            M(1, hoy, "Pollo entero 3500 cup"),
            M(2, hoy, "Paquete de pollo de muslos 10 lb en 9300"),
            M(3, hoy.minusDays(1), "Pechuga de pollo 2 kg 3600 cup"),
            M(4, hoy, "Sazón de pollo 80 cup c/u"),
        )))
        val i = arviko.motor.busqueda.InterpreteConsulta(hoy = { hoy })
        val r = repo.buscar(i.interpretar("pollo").copy(orden = arviko.motor.busqueda.Orden.FECHA), 50)
        // Hoy primero, y dentro de hoy la coincidencia exacta («pollo») antes que «muslo de pollo».
        assertEquals(listOf("pollo", "muslo de pollo", "pechuga de pollo"), r.filas.map { it.producto })
    }

    @Test fun `el mismo archivo dos veces no hace nada aunque se renombre`() = runBlocking {
        val a = archivo("a.json", base)
        servicio.importar(a)
        val copia = File(dir, "renombrado.json").also { a.copyTo(it) }
        val r = servicio.importar(copia)
        assertTrue(r.yaImportado)
        assertEquals(6, db.dao().recuento().ofertas)
        assertEquals(1, db.dao().ultimasImportaciones(10).size)
    }

    @Test fun `otra exportacion del mismo grupo - edicion, nuevos, sin cambios y borrados en el rango`() = runBlocking {
        servicio.importar(archivo("a.json", base))
        val segunda = listOf(
            M(1, hoy.minusDays(1), "Vendo pollo entero 5 lb a 2300 cup", editado = true), // editado
            M(2, hoy.minusDays(1), "Arroz 5 kg importado 3000 cup, disponible"),           // igual
            // 3 desaparece (borrado en Telegram, dentro del rango)
            M(4, hoy, "No hay pollo hoy, se acabó"),
            M(7, hoy, "Pechuga 2 kg x 3600 cup, llamar al 53123456 o @pepe_ventas"),
            M(8, hoy, "Frijoles 1 lb negros 250 cup"),                                       // nuevo
        )
        val r = servicio.importar(archivo("b.json", segunda))
        assertEquals(1, r.nuevos); assertEquals(1, r.actualizados); assertEquals(3, r.sinCambios); assertEquals(1, r.borrados)
        assertEquals(listOf(230000L), repo.buscar("pollo").filas.filter { it.producto == "pollo" }.map { it.precioCentimos })
        assertEquals(0, db.dao().contarFts("aceite"), "el mensaje borrado sale también del índice")
        assertEquals(listOf("frijoles negro"), repo.buscar("frijoles").filas.map { it.producto })
    }

    @Test fun `los borrados solo se reflejan dentro del rango que cubre la exportacion`() = runBlocking {
        servicio.importar(archivo("a.json", base))
        // Exportación que solo cubre «hoy»: los mensajes de ayer no se tocan.
        val soloHoy = listOf(M(4, hoy, "No hay pollo hoy, se acabó"), M(7, hoy, "Pechuga 2 kg x 3600 cup"))
        val r = servicio.importar(archivo("hoy.json", soloHoy))
        assertEquals(1, r.borrados) // el 3 (de hoy) ya no está; el 1 y el 2 (de ayer) se conservan
        assertEquals(1, repo.buscar("pollo").filas.count { it.producto == "pollo" })
    }

    @Test fun `rechazos - tipos que no son grupo, sin tipo, archivo cortado y html`() = runBlocking {
        for (tipo in listOf("public_channel", "personal_chat", "bot_chat", "saved_messages"))
            assertFailsWith<ErrorImportacion>(tipo) { servicio.importar(archivo("$tipo.json", base, tipo = tipo)) }
        assertFailsWith<ErrorImportacion> { servicio.importar(archivo("sintipo.json", base, tipo = null)) }
        val cortado = Exportaciones.json("G", base).dropLast(40)
        assertFailsWith<ErrorImportacion> { servicio.importar(Exportaciones.escribir(dir, "cortado.json", cortado)) }
        assertFailsWith<ErrorImportacion> { servicio.importar(Exportaciones.escribir(dir, "e.html", "<html>…</html>")) }
        assertEquals(0, db.dao().recuento().mensajes, "ningún rechazo deja datos a medias")
        assertEquals(0, db.dao().ultimasImportaciones(10).size)
    }

    @Test fun `grupo sin id - se asigna por nombre si hay uno y se pide indicarlo si hay varios`() = runBlocking {
        servicio.importar(archivo("a.json", base.take(2), chatId = null))
        val r = servicio.importar(archivo("b.json", base.drop(2), chatId = null))
        assertEquals(1, db.dao().grupos().size)
        assertTrue(r.avisos.any { "por su nombre" in it })
    }

    @Test fun `grupo excluido no admite importaciones`() = runBlocking {
        val r = servicio.importar(archivo("a.json", base))
        val g = db.dao().grupo(r.grupoId)!!
        db.dao().actualizarGrupo(g.copy(excluidoMotivo = "contenido protegido"))
        val nueva = archivo("b.json", base + M(9, hoy, "Azucar 1 kg 320 cup"))
        assertFailsWith<ErrorImportacion> { servicio.importar(nueva) }
        Unit
    }

    // --- Privacidad -----------------------------------------------------------------
    @Test fun `privacidad - no se guarda remitente, contactos ni ruta del archivo`() = runBlocking {
        servicio.importar(archivo("a.json", base))
        val texto = db.dao().textoDe(1, 7) ?: db.dao().grupos().first().let { db.dao().textoDe(it.id, 7) }!!
        for (prohibido in listOf("Vendedor Secreto", "user99999", "53123456", "pepe_ventas")) assertTrue(prohibido !in texto, texto)
        assertEquals("a.json", db.dao().ultimasImportaciones(1).single().nombreArchivo)
        // La oferta del mensaje 7 se extrae igual.
        assertEquals(listOf(360000L), repo.buscar("pechuga de pollo").filas.map { it.precioCentimos })
    }

    // --- Retención e historial de precios -------------------------------------------
    @Test fun `pasados 30 dias se borra el texto pero se conservan los precios`() = runBlocking {
        val viejos = listOf(M(1, hoy.minusDays(40), "Arroz 1 lb a 110 cup"), M(2, hoy.minusDays(10), "Arroz 1 lb a 125 cup"))
        val r = servicio.importar(archivo("v.json", viejos))
        val g = r.grupoId
        assertEquals("", db.dao().textoDe(g, 1), "el texto de hace 40 días no se guarda")
        assertTrue(db.dao().textoDe(g, 2)!!.isNotEmpty())
        val hist = repo.historial("arroz")
        assertEquals(listOf(11000L, 12500L), hist.map { it.precioCentimos })
        assertEquals(listOf(true, false), hist.map { it.textoPurgado })
        // Reimportar una exportación con el mensaje viejo no recupera su texto.
        servicio.importar(archivo("v2.json", viejos + M(3, hoy, "Arroz 1 lb 120 cup")))
        assertEquals("", db.dao().textoDe(g, 1))
        // Retención manual.
        val s2 = ServicioImportacion(db, hoy = { hoy.plusDays(25) })
        assertEquals(1, s2.aplicarRetencion(30))
        assertEquals("", db.dao().textoDe(g, 2))
        assertEquals(3, repo.historial("arroz").size)
    }

    // --- Búsqueda y comparación ---------------------------------------------------------
    @Test fun `buscar arroz incluye variantes y comparar no las mezcla`() = runBlocking {
        servicio.importar(archivo("a.json", base + M(10, hoy, "Arroz 5 kg 2800 cup")))
        assertEquals(setOf("arroz", "arroz importado"), repo.buscar("arroz").filas.map { it.producto }.toSet())
        val c = repo.comparar("arroz")
        assertTrue(c.grupos.flatMap { it.filas }.all { it.producto == "arroz" })
        assertEquals(listOf(264.5547, 560.0), c.grupos.single().filas.map { it.precioUnitario })
        assertEquals(listOf("arroz importado"), repo.comparar("arroz importado").grupos.single().filas.map { it.producto })
    }

    @Test fun `filtros de precio en centimos, moneda y agotados`() = runBlocking {
        servicio.importar(archivo("a.json", base + M(11, hoy, "Aceite 1 L a 1.425,50 cup")))
        assertEquals(listOf(95000L, 142550L), repo.buscar("aceite").filas.map { it.precioCentimos })
        assertEquals(listOf(95000L), repo.buscar("aceite hasta 1.000 cup").filas.map { it.precioCentimos })
        // Desde la 0.9.1 «pollo» también trae «pechuga de pollo»; aquí se mira solo el pollo entero.
        assertEquals(1, repo.buscar("pollo").filas.count { it.producto == "pollo" })
        assertEquals(2, repo.buscar("pollo incluso agotados").filas.count { it.producto == "pollo" })
    }

    @Test fun `busqueda libre usa el indice FTS`() = runBlocking {
        servicio.importar(archivo("a.json", base + M(12, hoy, "Vendo bicicleta electrica 900 usd")))
        assertEquals(listOf(90000L), repo.buscar("bicicleta").filas.map { it.precioCentimos })
        assertTrue(repo.buscar("hola").filas.isEmpty())
    }

    @Test fun `duplicados entre grupos se marcan sin borrar y se muestran una vez`() = runBlocking {
        val texto = "Vendo pollo entero 5 lb a 2500 cup, buen precio. Interesados al privado."
        servicio.importar(archivo("a.json", listOf(M(1, hoy, texto, hora = 9)), chatId = 1, grupo = "Grupo 1"))
        // Casi igual (cambia una palabra): duplicado confirmado por el deduplicador.
        val r = servicio.importar(archivo("b.json", listOf(M(1, hoy, texto.replace("al privado", "por privado"), hora = 11)), chatId = 2, grupo = "Grupo 2"))
        assertEquals(1, r.clustersDuplicados)
        assertEquals(2, db.dao().recuento().ofertas, "no se borra nada")
        val b = repo.buscar("pollo")
        assertEquals(1, b.filas.size, "el mismo anuncio se muestra una vez")
        assertEquals("Grupo 2", b.filas.single().grupo, "se queda la publicación más reciente")
        assertEquals(2, b.vecesPublicado[b.filas.single().ofertaId])
    }

    @Test fun `republicaciones exactas del mismo grupo se muestran una vez, la mas reciente`() = runBlocking {
        val ms = (1L..50L).map { M(it, hoy.minusDays(it % 5), "Champú sin sal 500 ml 3500 cup") }
        servicio.importar(archivo("rep.json", ms))
        val b = repo.buscar("champu")
        assertEquals(1, b.filas.size)
        assertEquals(hoy.toEpochDay(), b.filas.single().fechaDia)
        assertEquals(50, b.vecesPublicado[b.filas.single().ofertaId])
        assertEquals("champu sin sal", b.filas.single().producto)
        assertEquals(1, db.dao().recuento().anunciosDistintos)
    }

    @Test fun `borrar un grupo elimina sus mensajes, ofertas e importaciones en cascada`() = runBlocking {
        val r = servicio.importar(archivo("a.json", base))
        db.dao().borrarGrupo(r.grupoId)
        val rec = db.dao().recuento()
        assertEquals(0, rec.mensajes); assertEquals(0, rec.ofertas)
        assertEquals(0, db.dao().contarFts("arroz"))
        assertEquals(0, db.dao().ultimasImportaciones(10).size)
    }

    @Test fun `el texto con sintaxis SQL o FTS se guarda y se busca como dato`() = runBlocking {
        servicio.importar(archivo("a.json", listOf(M(1, hoy, "'; DROP TABLE oferta; -- arroz 100 cup"), M(2, hoy, "Arroz \"OR\" 1=1 120 cup"))))
        assertEquals(2, db.dao().recuento().ofertas)
        assertEquals(listOf(10000L, 12000L), repo.buscar("arroz").filas.map { it.precioCentimos })
        assertEquals(1, db.dao().contarFts("drop"))
    }

    @Test fun `prefijo FTS como en el prototipo sqlite-jdbc`() = runBlocking {
        servicio.importar(archivo("a.json", base))
        assertEquals(2, db.dao().contarFts("arro*"))
    }

    @Test fun `medicamentos - marca guardada, filtro para ocultarlos y recuento`() = runBlocking {
        servicio.importar(archivo("m.json", listOf(
            M(1, hoy, "Amoxicilina 500 mg 600 cup"), M(2, hoy, "Clonazepam 2mg 10 pastillas 1200 cup"), M(3, hoy, "Arroz 5 kg 3000 cup"))))
        val todo = repo.buscar("ofertas de hoy").filas
        assertEquals(3, todo.size)
        assertEquals(listOf(true, true, false), todo.sortedBy { it.mensajeIdOrigen }.map { it.esMedicamento })
        assertEquals(listOf(false, true, false), todo.sortedBy { it.mensajeIdOrigen }.map { it.medicamentoControlado })
        assertEquals(listOf("arroz"), repo.buscar("ofertas de hoy sin medicamentos").filas.map { it.producto })
        assertEquals(2, repo.buscar("medicamentos").filas.size)
        val r = db.dao().recuento()
        assertEquals(2, r.medicamentos); assertEquals(1, r.controlados)
    }

    @Test fun `contactar - enlace al mensaje original en supergrupos y ningun telefono guardado`() = runBlocking {
        servicio.importar(archivo("s.json", listOf(M(77, hoy, "Arroz 5 kg 3000 cup, teléfono 53123456")), tipo = "private_supergroup", chatId = 1234567890))
        val f = repo.buscar("arroz").filas.single()
        assertEquals("https://t.me/c/1234567890/77", RepositorioOfertas.enlaceTelegram(f))
        assertTrue("53123456" !in db.dao().textoDe(f.grupoId, 77)!!)
        servicio.importar(archivo("b.json", listOf(M(5, hoy, "Aceite 1 L 950 cup")), tipo = "private_group", chatId = 55))
        assertNull(RepositorioOfertas.enlaceTelegram(repo.buscar("aceite").filas.single()), "los grupos básicos no tienen enlaces a mensajes")
    }

    @Test fun `en divisas se ven quien compra y quien vende, cada uno con su etiqueta`() = runBlocking {
        servicio.importar(archivo("d.json", listOf(M(1, hoy, "Compro USD a 930"), M(2, hoy, "Vendo USD a 990"))))
        // Desde la 0.9.2: quien quiere cambiar dólares busca quién los COMPRA, así que salen las dos caras.
        val filas = repo.buscar("dolares").filas
        assertEquals(setOf("Compra dólares" to 93000L, "Vende dólares" to 99000L),
            filas.map { RepositorioOfertas.accionDivisa(it) to it.precioCentimos }.toSet())
        assertEquals(2, repo.buscar("dolares quien compra").filas.size)
        val r = db.dao().recuento(); assertEquals(1, r.compras); assertEquals(2, r.divisas)
    }

    @Test fun `moneda por defecto CUP marcada como supuesta y cambiable por grupo`() = runBlocking {
        val r = servicio.importar(archivo("c.json", listOf(M(1, hoy, "Vinagre 1 L 450"), M(2, hoy, "Aceite 1 L 950 cup"), M(3, hoy, "Laptop 450 usd"))))
        val f = repo.buscar("vinagre").filas.single()
        assertEquals("CUP", f.moneda); assertTrue(f.monedaSupuesta)
        val aceite = repo.buscar("aceite").filas.single()
        assertEquals("CUP", aceite.moneda); assertEquals(false, aceite.monedaSupuesta, "escrita, no supuesta")
        assertEquals("USD", repo.buscar("laptop").filas.single().moneda)
        assertEquals(1, db.dao().recuento().monedaSupuesta)
        // El usuario decide que en ese grupo no se suponga nada.
        db.dao().fijarMonedaPorDefecto(r.grupoId, null)
        assertEquals(1, db.dao().cambiarMonedaSupuesta(r.grupoId, null))
        val sin = repo.buscar("vinagre").filas.single()
        assertNull(sin.moneda); assertEquals(false, sin.monedaSupuesta)
        assertEquals("CUP", repo.buscar("aceite").filas.single().moneda)
    }

    @Test fun `precio dudoso - muy por debajo de la mediana se marca sin borrar y va al final`() = runBlocking {
        val normales = listOf(4200, 4300, 4500, 4400, 4600, 4250).mapIndexed { i, p -> M(i + 1L, hoy, "Pollo 10 lb $p cup") }
        servicio.importar(archivo("p.json", normales + M(50, hoy, "Pollo 10 lb 300 cup")))
        assertEquals(7, db.dao().recuento().ofertas, "no se borra nada")
        // (Los precios normales, a menos del 3 % entre sí, el deduplicador los agrupa en un anuncio.)
        val filas = repo.buscar("pollo").filas
        assertEquals(listOf(30000L), filas.filter { it.precioDudoso }.map { it.precioCentimos })
        assertTrue(filas.last().precioDudoso, "el dudoso no encabeza «el más barato»")
        assertEquals(1, db.dao().recuento().preciosDudosos)
    }

    @Test fun `precio dudoso - con pocos anuncios no se marca nada`() = runBlocking {
        servicio.importar(archivo("q.json", listOf(M(1, hoy, "Aceite 1 L 950 cup"), M(2, hoy, "Aceite 1 L 90 cup"))))
        assertTrue(repo.buscar("aceite").filas.none { it.precioDudoso })
    }

    @Test fun `precio dudoso - una republicacion masiva no cambia la mediana`() {
        val filas = (1..100L).map { FilaPrecio(it, 1, "CUP", null, 1000, null, null) } +
            listOf(4000L, 4200, 4400, 4600, 4800).mapIndexed { i, p -> FilaPrecio(200L + i, 1, "CUP", null, p * 100, null, null) }
        // Distintos: 10, 4000, 4200, 4400, 4600, 4800 -> mediana 4300; 10 < 430 -> dudoso (los 100 duplicados).
        assertEquals(100, PreciosDudosos.calcular(filas).size)
    }

    @Test fun `solo se guardan los ultimos 60 dias y lo antiguo se borra`() = runBlocking {
        val ms = listOf(M(1, hoy.minusDays(70), "Arroz 1 lb 300 cup"), M(2, hoy.minusDays(59), "Arroz 1 lb 320 cup"), M(3, hoy, "Arroz 1 lb 350 cup"))
        val r = servicio.importar(archivo("a.json", ms))
        assertEquals(1, r.antiguos); assertEquals(2, r.nuevos)
        assertEquals(setOf(32000L, 35000L), repo.historial("arroz").map { it.precioCentimos }.toSet())
        // Pasan 5 días: el de hace 59 ya supera el límite y se borra al aplicar la antigüedad.
        val despues = ServicioImportacion(db, hoy = { hoy.plusDays(5) })
        assertEquals(1, despues.aplicarAntiguedad(60))
        assertEquals(listOf(35000L), repo.historial("arroz").map { it.precioCentimos })
        // Límite configurable.
        val r2 = servicio.importar(archivo("b.json", ms + M(4, hoy.minusDays(20), "Aceite 1 L 900 cup")), OpcionesImportacion(diasMaximos = 10))
        assertEquals(3, r2.antiguos)
    }

    @Test fun `vigencia y precio unitario quedan guardados`() = runBlocking {
        servicio.importar(archivo("a.json", listOf(M(1, hoy, "Aceite 1 L 950 cup, oferta hasta el 5/12"))))
        val f = repo.buscar("aceite").filas.single()
        assertEquals(LocalDate.of(2026, 12, 5).toEpochDay(), f.vigenteHasta)
        assertEquals(950.0, f.precioUnitario)
        assertNull(f.variante)
    }
}
