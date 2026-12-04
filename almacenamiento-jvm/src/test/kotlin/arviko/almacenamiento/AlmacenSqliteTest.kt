package arviko.almacenamiento

import java.time.LocalDate
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class AlmacenSqliteTest {
    private val hoy = LocalDate.of(2026, 12, 2)
    private lateinit var a: AlmacenSqlite
    private var buty = 0L
    private var servy = 0L

    @BeforeTest fun abrir() {
        a = AlmacenSqlite.abrir(":memory:")
        println("SQLite JVM: ${a.versionSqlite()}")
        buty = a.crearGrupo("La Tiendita de Colón", 1001)
        servy = a.crearGrupo("Ofertas de Colón", 1002)
        a.guardarMensaje(buty, 1, hoy, "Vendo pollo entero 5 lb a 2500 cup")
        a.guardarMensaje(buty, 2, hoy.minusDays(1), "Arroz 5 kg — 3000 cup, disponible")
        a.guardarMensaje(servy, 1, hoy, "• Arroz 1 lb 120 cup\n• Aceite 1 L 950 cup")
        a.guardarMensaje(servy, 2, hoy.minusDays(40), "Arroz 1 lb a 110 cup (vieja)")
        a.guardarMensaje(servy, 3, hoy, "No hay arroz hoy, se acabó")
    }

    @AfterTest fun cerrar() = a.close()

    @Test fun `guarda mensajes y una fila de oferta por producto`() {
        assertEquals(5, a.contar("mensaje"))
        assertEquals(6, a.contar("oferta")) // la publicación con viñetas genera 2
    }

    @Test fun `busqueda FTS con prefijo, producto y orden por precio`() {
        val r = a.buscar("arro*", producto = "arroz")
        assertEquals(listOf(110.0, 120.0, 3000.0), r.map { it.precio })
        assertTrue(r.none { it.disponibilidad == "NO_DISPONIBLE" })
    }

    @Test fun `filtro de moneda y precio maximo`() {
        assertEquals(listOf(110.0, 120.0), a.buscar("arroz", producto = "arroz", moneda = "CUP", precioMax = 500.0).map { it.precio })
    }

    @Test fun `la publicacion con varios productos devuelve solo la oferta pedida`() {
        val r = a.buscar("aceite", producto = "aceite")
        assertEquals(listOf(950.0), r.map { it.precio })
    }

    @Test fun `una edicion reemplaza el texto y reextrae sin duplicar`() {
        a.guardarMensaje(buty, 1, hoy, "Vendo pollo entero 5 lb a 2300 cup (rebajado)")
        assertEquals(listOf(2300.0), a.buscar("pollo", producto = "pollo").map { it.precio })
        assertEquals(1, a.contarFts("pollo"))
        assertEquals(0, a.contarFts("2500"))
    }

    @Test fun `el mismo texto no reescribe nada`() {
        assertEquals(1, a.guardarMensaje(buty, 1, hoy, "Vendo pollo entero 5 lb a 2500 cup"))
        assertEquals(5, a.contar("mensaje"))
    }

    @Test fun `borrar un mensaje elimina sus ofertas y su entrada FTS`() {
        assertTrue(a.borrarMensaje(servy, 1))
        assertEquals(0, a.buscar("aceite").size)
        assertEquals(0, a.contarFts("aceite"))
        assertEquals(4, a.contar("oferta"))
    }

    @Test fun `desactivar un grupo borra todos sus datos y deja de aceptar mensajes`() {
        a.desactivarGrupo(servy)
        assertEquals(2, a.contar("mensaje"))
        assertEquals(-1, a.guardarMensaje(servy, 9, hoy, "Aceite 1 L 900 cup"))
        assertEquals(0, a.contarFts("aceite"))
    }

    @Test fun `grupo protegido se purga y no vuelve a guardar`() {
        a.marcarProtegido(buty)
        assertEquals(0, a.buscar("pollo").size)
        assertEquals(-1, a.guardarMensaje(buty, 3, hoy, "Pollo 2000 cup"))
    }

    @Test fun `retencion borra lo antiguo`() {
        assertEquals(1, a.aplicarRetencion(hoy.minusDays(30)))
        assertEquals(listOf(120.0, 3000.0), a.buscar("arroz", producto = "arroz").map { it.precio })
    }

    @Test fun `el texto con comillas o sintaxis SQL se guarda como dato`() {
        a.guardarMensaje(buty, 50, hoy, "'; DROP TABLE oferta; -- arroz 100 cup")
        assertTrue(a.contar("oferta") >= 7)
        assertTrue(a.buscar("drop").isNotEmpty())
    }

    @Test fun `privacidad - el esquema no tiene columnas de datos personales`() {
        val todas = listOf("grupo", "mensaje", "oferta").flatMap { a.columnas(it) }
        for (prohibida in listOf("remitente", "autor", "usuario", "telefono", "nombre_usuario", "from_id", "sender"))
            assertTrue(todas.none { it.contains(prohibida) }, "columna sospechosa: $prohibida en $todas")
    }

    @Test fun `privacidad - no se guardan menciones ni telefonos pero la oferta se extrae`() {
        assertEquals(1, a.guardarMensaje(buty, 70, hoy, "Pechuga 2 kg x 3600 cup, llamar al 53123456 o @pepe_ventas"))
        val guardado = a.textoGuardado(buty, 70)!!
        assertTrue("53123456" !in guardado && "pepe_ventas" !in guardado, guardado)
        assertEquals(listOf(3600.0), a.buscar("pechuga", producto = "pechuga de pollo").map { it.precio })
    }

    @Test fun `rendimiento - 5000 mensajes y busqueda FTS`() {
        val t0 = System.nanoTime()
        for (i in 0 until 5000) a.guardarMensaje(buty, 10_000L + i, hoy.minusDays((i % 30).toLong()), "Arroz 1 lb a ${100 + i % 400} cup, disponible")
        val msInsertar = (System.nanoTime() - t0) / 1_000_000
        val t1 = System.nanoTime()
        repeat(20) { a.buscar("arroz", producto = "arroz", moneda = "CUP", precioMax = 150.0) }
        val msBuscar = (System.nanoTime() - t1) / 1_000_000
        println("RENDIMIENTO SQLITE: insertar 5000 = $msInsertar ms; 20 búsquedas = $msBuscar ms")
        assertTrue(msInsertar < 60_000)
    }
}
