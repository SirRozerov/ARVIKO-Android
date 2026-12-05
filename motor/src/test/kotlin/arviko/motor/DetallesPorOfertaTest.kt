package arviko.motor

import arviko.motor.extraccion.ExtractorOfertas
import arviko.motor.modelo.Publicacion
import arviko.motor.normalizacion.Texto
import arviko.motor.reglas.DetectorDetalles
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Prueba real de la 0.7 (3 dic 2026): «domicilio a partir de 2» de la salchicha salía en el
 * aceite. Las condiciones de una línea valen para esa oferta; el pie, para las demás.
 * Texto que imita el real.
 */
class DetallesPorOfertaTest {
    private val ex = ExtractorOfertas()

    private fun detalles(texto: String): Map<String, List<String>> {
        val t = Texto.normalizar(texto)
        val os = ex.extraer(Publicacion("p", "g", CorpusFicticio.HOY, t)).ofertas
        val ds = DetectorDetalles.porOferta(t, os.map { it.textoSegmento })
        return os.indices.associate { os[it].producto to ds[it].map { d -> d.completo } }
    }

    @Test fun `la condicion de una linea no pasa a otro producto y el pie vale para el resto`() {
        val d = detalles("""
            Paquete de salchicha de pollo de 10 unidades en 1250 con domicilio a partir de 2 paquetes
            Picadillo de pollo en 790 la libra domicilio a partir de 3 lb
            Pomo de aceite de 900 ml en 2750
            Ofertamos además combos para el exterior
            Domicilio gratis y rápido
        """.trimIndent())
        assertEquals(listOf("Paquete", "Domicilio gratis a partir de 2 paquetes"), d["salchichas"])
        assertEquals(listOf("Por peso", "Domicilio gratis a partir de 3 lb"), d["picadillo"])
        assertEquals(listOf("Pomo", "Domicilio gratis"), d["aceite"])
    }

    @Test fun `pago general y garantia propia`() {
        val d = detalles("""
            No se acepta transferencia
            Ventilador nuevo 32000 cup, garantía de 3 meses
            Arroz 5 kg 3000 cup
        """.trimIndent())
        assertEquals(listOf("Solo efectivo", "Nuevo", "Garantía 3 meses"), d["ventilador"])
        assertEquals(listOf("Solo efectivo"), d["arroz"])
    }
}
