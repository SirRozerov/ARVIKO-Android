package arviko.motor

import arviko.motor.busqueda.InterpreteConsulta
import arviko.motor.busqueda.MotorBusqueda
import arviko.motor.busqueda.Orden
import arviko.motor.modelo.Moneda
import arviko.motor.modelo.Publicacion
import java.time.LocalDate
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class BusquedaTest {
    private val interprete = InterpreteConsulta(hoy = { CorpusFicticio.HOY })
    private lateinit var motor: MotorBusqueda

    @BeforeTest fun preparar() {
        motor = MotorBusqueda(interprete = interprete)
        CorpusFicticio.PUBLICACIONES.forEach(motor::indexar)
    }

    // --- Interpretación --------------------------------------------------------
    @Test fun `interpreta producto moneda y maximo`() {
        val c = interprete.interpretar("arroz hasta 3000 cup")
        assertEquals("arroz", c.producto)
        assertEquals(Moneda.CUP, c.moneda)
        assertEquals(3000.0, c.precioMax)
    }

    @Test fun `rango con k y sin moneda se filtra en CUP (supuesto)`() {
        // Cambio del 4 dic 2026 (prueba de calidad con datos reales): antes se descartaba el tope.
        val c = interprete.interpretar("pollo entre 2k y 3k")
        assertEquals(2000.0, c.precioMin); assertEquals(3000.0, c.precioMax)
        assertTrue("moneda_supuesta_cup" in c.dudas)
        val conMoneda = interprete.interpretar("pollo entre 2k y 3k cup")
        assertEquals(2000.0, conMoneda.precioMin); assertEquals(3000.0, conMoneda.precioMax)
    }

    @Test fun `precision decimal en filtros de precio`() {
        assertEquals(1425.5, interprete.interpretar("aceite hasta 1.425,50 cup").precioMax)
        assertEquals(2500.0, interprete.interpretar("pollo hasta 2,5k cup").precioMax)
        assertEquals(2500.0, interprete.interpretar("pollo hasta 2.500 cup").precioMax)
    }

    @Test fun `rango invertido y monedas distintas son dudas`() {
        assertTrue("rango_invertido" in interprete.interpretar("arroz entre 3000 y 2000 cup").dudas)
        assertTrue("monedas_distintas_en_el_rango" in interprete.interpretar("arroz entre 10 usd y 3000 cup").dudas)
    }

    @Test fun `orden por kilo y por fecha`() {
        assertEquals(Orden.PRECIO_UNITARIO, interprete.interpretar("arroz mas barato por kilo").orden)
        assertEquals(Orden.FECHA, interprete.interpretar("aceite mas reciente").orden)
        assertEquals(Orden.PRECIO_DESC, interprete.interpretar("telefonos mas caros").orden)
    }

    @Test fun `exclusiones no se confunden con el producto`() {
        val c = interprete.interpretar("aceite sin soya")
        assertEquals("aceite", c.producto)
        assertEquals(listOf("soya"), c.excluir)
    }

    @Test fun `dame 2 kg es cantidad y no limite`() {
        assertNull(interprete.interpretar("dame 2 kg de arroz").limite)
        assertEquals(3, interprete.interpretar("dame 3 arroz").limite)
    }

    @Test fun `fechas relativas`() {
        val c = interprete.interpretar("ofertas de hoy")
        assertEquals(CorpusFicticio.HOY, c.desde); assertEquals(CorpusFicticio.HOY, c.hasta)
    }

    @Test fun `regresion - refinar conserva hasta`() {
        val inicial = interprete.interpretar("arroz hasta el 5/12")
        assertEquals(LocalDate.of(2026, 12, 5), inicial.hasta)
        val refinada = inicial.refinar(interprete.interpretar("hasta 3000 cup"))
        assertEquals(LocalDate.of(2026, 12, 5), refinada.hasta, "el refinamiento no debe perder la fecha límite")
        assertEquals(3000.0, refinada.precioMax)
        assertEquals("arroz", refinada.producto)
    }

    @Test fun `refinar con otro producto limpia el precio anterior`() {
        val r = interprete.interpretar("pollo hasta 2000 cup").refinar(interprete.interpretar("aceite"))
        assertEquals("aceite", r.producto)
        assertNull(r.precioMax)
    }

    // --- Ejecución -----------------------------------------------------------------
    @Test fun `busca producto y excluye agotados`() {
        val r = motor.buscar("pollo")
        assertEquals(setOf("LB-0001", "SCP-0042"), r.ofertas.map { it.referencia }.toSet())
        assertTrue(r.ofertas.none { it.referencia == "LB-0031" }, "«No hay pollo hoy» no es una oferta disponible")
    }

    @Test fun `pedir pollo no mezcla pechuga pero la ofrece como relacionada`() {
        val r = motor.buscar("pollo")
        assertTrue(r.ofertas.none { it.oferta.producto == "pechuga de pollo" })
        assertEquals(setOf("SRV-0110", "SRV-0111"), r.relacionados.map { it.referencia }.toSet())
    }

    @Test fun `pechuga no devuelve pollo entero`() {
        val r = motor.buscar("pechuga de pollo")
        assertEquals(setOf("SRV-0110", "SRV-0111"), r.ofertas.map { it.referencia }.toSet())
    }

    @Test fun `ordena por precio dentro de cada moneda`() {
        val r = motor.buscar("arroz")
        assertEquals(listOf(110.0, 120.0, 125.0, 3000.0), r.ofertas.map { it.oferta.precio?.valor })
    }

    @Test fun `ordena por precio unitario`() {
        val r = motor.buscar("arroz mas barato por kilo")
        assertEquals("CM-1900", r.ofertas.first().referencia)
        assertEquals("LB-0012", r.ofertas.last().referencia)
    }

    @Test fun `filtro de precio con moneda`() {
        val r = motor.buscar("arroz hasta 120 cup")
        assertEquals(setOf("CM-1900", "CM-2011"), r.ofertas.map { it.referencia }.toSet())
    }

    @Test fun `categoria telefonos`() {
        val r = motor.buscar("telefonos")
        assertEquals(3, r.total)
        assertTrue(r.ofertas.all { it.oferta.moneda == Moneda.USD })
    }

    @Test fun `ofertas de hoy sin producto`() {
        val r = motor.buscar("ofertas de hoy")
        // Publicaciones de hoy en el corpus, sin la de «No hay pollo hoy» (agotada).
        assertEquals(setOf("LB-0001", "SCP-0042", "SRV-0111", "SCP-0044", "VC-9003"), r.ofertas.map { it.referencia }.toSet())
    }

    @Test fun `consulta sin criterio no devuelve todo`() {
        val r = motor.buscar("hola")
        // «hola» no está en el léxico: se busca como término libre y no hay coincidencias.
        assertTrue(r.ofertas.isEmpty())
    }

    @Test fun `busqueda tolerante a errores en terminos libres`() {
        motor.indexar(Publicacion("X-1", "g", CorpusFicticio.HOY, "Vendo bicicleta electrica 900 usd"))
        assertEquals(listOf("X-1"), motor.buscar("bisicleta").ofertas.map { it.referencia })
    }

    @Test fun `busqueda tolerante a errores en el producto`() {
        assertEquals(2, motor.buscar("aseite").total)
        assertEquals(2, motor.buscar("detergemte").total)
    }

    @Test fun `limite`() {
        val r = motor.buscar("top 2 arroz")
        assertEquals(2, r.ofertas.size)
        assertEquals(4, r.total)
    }

    @Test fun `retirar un mensaje borrado`() {
        motor.retirar("LB-0001")
        assertEquals(listOf("SCP-0042"), motor.buscar("pollo").ofertas.map { it.referencia })
    }

    @Test fun `incluir agotados solo si se pide`() {
        assertTrue(motor.buscar("pollo incluso agotados").ofertas.any { it.referencia == "LB-0031" })
    }
}
