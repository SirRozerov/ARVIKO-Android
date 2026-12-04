package arviko.motor

import arviko.motor.extraccion.ExtractorOfertas
import arviko.motor.modelo.Moneda
import arviko.motor.modelo.UnidadBase
import arviko.motor.reglas.ClasificadorRespuesta
import arviko.motor.reglas.Comparador
import arviko.motor.reglas.Deduplicador
import arviko.motor.reglas.OfertaFechada
import arviko.motor.reglas.OfertaIndexada
import arviko.motor.reglas.TipoRespuesta
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ReglasTest {
    private val ex = ExtractorOfertas()

    // --- Respuestas de vendedores ---------------------------------------------
    @Test fun `regresion - no disponible es sin disponibilidad`() {
        for (r in listOf("no disponible", "No está disponible", "ya no hay", "no tengo", "se acabó", "Agotado, disculpa", "no lo tengo")) {
            assertEquals(TipoRespuesta.SIN_DISPONIBILIDAD, ClasificadorRespuesta.clasificar(r).tipo, r)
        }
    }

    @Test fun `confirmaciones`() {
        for (r in listOf("Sí tengo", "si hay", "dale, disponible", "Claro que sí")) {
            assertEquals(TipoRespuesta.CONFIRMACION, ClasificadorRespuesta.clasificar(r).tipo, r)
        }
    }

    @Test fun `oferta modificada`() {
        assertEquals(TipoRespuesta.OFERTA_MODIFICADA, ClasificadorRespuesta.clasificar("Si tengo, te lo dejo en 2400").tipo)
        assertEquals(TipoRespuesta.OFERTA_MODIFICADA, ClasificadorRespuesta.clasificar("hay, pero ahora está a 2700").tipo)
    }

    @Test fun `ambiguas y vacias`() {
        assertEquals(TipoRespuesta.AMBIGUA, ClasificadorRespuesta.clasificar("mañana te digo").tipo)
        assertEquals(TipoRespuesta.AMBIGUA, ClasificadorRespuesta.clasificar("si, pero no hay de 5 kg").tipo)
        assertEquals(TipoRespuesta.AMBIGUA, ClasificadorRespuesta.clasificar("👍").tipo)
        assertEquals(TipoRespuesta.SIN_RESPUESTA, ClasificadorRespuesta.clasificar("").tipo)
        assertEquals(TipoRespuesta.SIN_RESPUESTA, ClasificadorRespuesta.clasificar(null).tipo)
    }

    // --- Deduplicación ------------------------------------------------------------
    private fun indexadas() = CorpusFicticio.PUBLICACIONES.mapIndexed { i, p ->
        OfertaIndexada(i.toLong() + 1, p.grupo, p.fecha, ex.extraer(p).ofertas.single())
    }

    @Test fun `mismo pollo en dos grupos con texto distinto es posible duplicado, no confirmado`() {
        // Igual que en Python (dedupe.py): sin apoyo textual el dato solo no confirma.
        val a = Deduplicador().analizar(indexadas())
        assertTrue(a.clusters.none { it.miembros.containsAll(listOf(1L, 2L)) })
        assertTrue(a.posibles.any { it.a == 1L && it.b == 2L && it.motivo.startsWith("mismo precio y cantidad") }, "posibles: ${a.posibles}")
    }

    @Test fun `republicacion casi identica se confirma`() {
        val base = indexadas()
        val repetida = OfertaIndexada(99, "Colón Matanzas", CorpusFicticio.HOY,
            ex.extraerTexto("Vendo pollo entero 5 lb a 2500 cup, buen precio. Interesados al privado!!")!!)
        val a = Deduplicador().analizar(base + repetida)
        assertTrue(a.clusters.any { it.miembros.containsAll(listOf(1L, 99L)) }, "clusters: ${a.clusters}")
    }

    @Test fun `texto identico con precio distinto es solo posible`() {
        val x = OfertaIndexada(1, "g", CorpusFicticio.HOY, ex.extraerTexto("Aceite de soya 1 litro 950 cup. Hay existencia.")!!)
        val y = OfertaIndexada(2, "g", CorpusFicticio.HOY, ex.extraerTexto("Aceite de soya 1 litro 990 cup. Hay existencia.")!!)
        val a = Deduplicador().analizar(listOf(x, y))
        assertTrue(a.clusters.isEmpty())
        assertEquals("texto prácticamente idéntico, pero precio distinto", a.posibles.single().motivo)
    }

    @Test fun `en el corpus ficticio no hay duplicados confirmados de arroz ni pechuga`() {
        val a = Deduplicador().analizar(indexadas())
        // Arroz 1 lb (5), 5 kg (6) y 1 libra (7): cantidades o precios distintos.
        // Pechugas 1800 (3) y 1750 (4): precio dentro del 3 %, pero texto distinto -> como mucho «posible».
        val idsAgrupados = a.clusters.flatMap { it.miembros }.toSet()
        assertTrue(idsAgrupados.intersect(setOf(3L, 4L, 5L, 6L, 7L)).isEmpty(), "clusters: ${a.clusters}")
        assertTrue(a.posibles.any { it.a == 3L && it.b == 4L }, "las pechugas deben salir como posible duplicado: ${a.posibles}")
    }

    @Test fun `no borra ni pierde ofertas`() {
        val entrada = indexadas()
        val a = Deduplicador().analizar(entrada)
        assertTrue(a.clusters.flatMap { it.miembros }.all { id -> entrada.any { it.id == id } })
        assertEquals(false, a.truncado)
    }

    @Test fun `el tope de pares se declara`() {
        val muchas = (1..80).map { OfertaIndexada(it.toLong(), "g", CorpusFicticio.HOY, ex.extraerTexto("Arroz 1 lb a ${100 + it} cup")!!) }
        val a = Deduplicador(maxParesTotal = 100).analizar(muchas)
        assertTrue(a.truncado)
        assertEquals(100, a.paresComparados)
    }

    @Test fun `parecido de texto`() {
        assertEquals(1.0, Deduplicador.parecido("arroz 5 kg 3000 cup", "arroz 5 kg 3000 cup"))
        assertEquals(0.0, Deduplicador.parecido("arroz 5 kg 3000 cup", "telefono samsung con cargador nuevo"))
    }

    // --- Comparación ----------------------------------------------------------------
    @Test fun `nunca mezcla monedas ni magnitudes y aparta lo no comparable`() {
        val ofertas = listOf("Arroz 5 kg 3000 cup", "arroz 1 libra 125 CUP", "Arroz 1 lb a 120 cup", "Arroz 1 kg 3 usd", "Arroz 3000 cup", "Arroz 5 kg \$3000")
            .mapIndexed { i, t -> OfertaFechada(ex.extraerTexto(t)!!, "g", "r$i", CorpusFicticio.HOY) }
        val c = Comparador.comparar(ofertas)
        assertEquals(listOf(Moneda.CUP to UnidadBase.KILOGRAMO, Moneda.USD to UnidadBase.KILOGRAMO), c.grupos.map { it.moneda to it.unidadBase })
        val cup = c.grupos.first()
        assertEquals(setOf("r0", "r1", "r2"), cup.ofertas.map { it.referencia }.toSet())
        assertEquals("r2", cup.mejor.referencia)
        assertEquals(mapOf("r4" to "sin cantidad: no hay precio por unidad", "r5" to "sin moneda declarada"),
            c.noComparables.associate { it.first.referencia to it.second })
    }

    @Test fun `ordena por precio unitario real`() {
        val ofertas = listOf("Arroz 5 kg 3000 cup", "arroz 1 libra 125 CUP", "Arroz 1 lb a 120 cup")
            .mapIndexed { i, t -> OfertaFechada(ex.extraerTexto(t)!!, "g", "r$i", CorpusFicticio.HOY) }
        val g = Comparador.comparar(ofertas).grupos.single()
        // 120/0,4536 = 264,6 CUP/kg; 125/0,4536 = 275,6; 3000/5 = 600.
        assertEquals(listOf("r2", "r1", "r0"), g.ofertas.map { it.referencia })
    }
}
