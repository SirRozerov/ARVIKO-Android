package arviko.motor

import arviko.motor.busqueda.InterpreteConsulta
import arviko.motor.busqueda.MotorBusqueda
import arviko.motor.extraccion.ExtractorOfertas
import arviko.motor.modelo.Publicacion
import arviko.motor.normalizacion.Texto
import arviko.motor.reglas.DetectorMedicamentos
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Marca de medicamentos (decisión del proyecto, 2 dic 2026): se marcan, se pueden ocultar y llevan aviso. */
class MedicamentosTest {
    private val ex = ExtractorOfertas()
    private fun det(t: String, pub: String = t) = DetectorMedicamentos.analizar(Texto.normalizar(t), Texto.normalizar(pub))
    private fun todas(t: String) = ex.extraer(Publicacion("p", "g", CorpusFicticio.HOY, t)).ofertas

    @Test fun `farmacos y palabras inequivocas se marcan`() {
        for (t in listOf("Amoxicilina 500 mg 600 cup", "Captopril 25 mg x 20", "Vendo medicamentos importados",
            "Jarabe para la tos 400 cup", "Ibuprofeno 400", "Rosefin 1g 750", "Farmacia a domicilio"))
            assertTrue(det(t).esMedicamento, t)
    }

    @Test fun `farmacos que se escapaban en la prueba real`() {
        for (t in listOf("Clopidogrel tab 650", "Hidrocortisona 1200", "Lisinopril tab 350", "Domperidona 350", "Miconazol crema 1200"))
            assertTrue(det(t).esMedicamento, t)
        assertTrue(det("Frasco 350", "Farmacia a domicilio\nFrasco 350").esMedicamento)
        assertFalse(det("Frasco de vainilla 1500").esMedicamento, "frasco sin contexto de farmacia no basta")
    }

    @Test fun `controlados aparte, tambien con faltas habituales`() {
        for (t in listOf("Clonazepam 2mg 10 pastillas 1200", "alprazolan redondo 850", "Diazepam 10mg 900", "Tramadol 50 mg"))
            assertTrue(det(t).controlado, t)
        assertFalse(det("Amoxicilina 500 mg").controlado)
        assertFalse(det("Paracetamol 500 mg").controlado)
    }

    @Test fun `pastillas o tabletas sin dosis ni contexto de farmacia no se marcan`() {
        for (t in listOf("Pastillas de cloro para el agua 200 cup", "Tabletas de jabón 150 cup", "Pastillas de menta 50 cup",
            "Shampoo 500 ml 2500 cup", "Arroz 5 kg 3000 cup", "Crema de peinar 2200", "Cápsulas de café 1500 cup"))
            assertFalse(det(t).esMedicamento, t)
    }

    @Test fun `pastillas con dosis o en una publicacion de farmacia si`() {
        assertTrue(det("Pastillas 500 mg 300 cup").esMedicamento)
        assertTrue(det("redondas 850", "Farmacia: redondas 850").esMedicamento.not(), "sin pastillas ni dosis no basta el contexto")
        assertTrue(det("tabletas 850", "Medicamentos buenos precios\ntabletas 850").esMedicamento)
    }

    @Test fun `la oferta lleva marca, aviso y categoria`() {
        val o = todas("Clonazepam 2mg 10 pastillas 1200 cup").single()
        assertTrue(o.esMedicamento); assertTrue(o.medicamentoControlado)
        assertEquals("medicamentos", o.categoria)
        assertTrue(o.avisos.any { "ilegal" in it }); assertTrue(o.avisos.any { "receta especial" in it })
        val arroz = todas("Arroz 5 kg 3000 cup").single()
        assertFalse(arroz.esMedicamento); assertTrue(arroz.avisos.none { "medicamento" in it })
    }

    @Test fun `en una lista mixta solo se marcan las lineas de medicamentos`() {
        val os = todas("Arroz 5 kg 3000 cup\nAceite 1 L 950 cup\nAmoxicilina 500 mg 600 cup")
        assertEquals(listOf("arroz" to false, "aceite" to false, "amoxicilina" to true), os.map { it.producto to it.esMedicamento })
    }

    @Test fun `el filtro sin medicamentos los oculta y no se toma como exclusion de texto`() {
        val i = InterpreteConsulta(hoy = { CorpusFicticio.HOY })
        val c = i.interpretar("ofertas de hoy sin medicamentos")
        assertTrue(c.ocultarMedicamentos); assertTrue(c.excluir.isEmpty())
        assertTrue(i.interpretar("busca medicamentos").categoria == "medicamentos")
        val motor = MotorBusqueda(interprete = i)
        motor.indexar(Publicacion("A", "g", CorpusFicticio.HOY, "Amoxicilina 500 mg 600 cup"))
        motor.indexar(Publicacion("B", "g", CorpusFicticio.HOY, "Arroz 5 kg 3000 cup"))
        assertEquals(setOf("A", "B"), motor.buscar("ofertas de hoy").ofertas.map { it.referencia }.toSet())
        assertEquals(setOf("B"), motor.buscar("ofertas de hoy sin medicamentos").ofertas.map { it.referencia }.toSet())
        assertEquals(setOf("A"), motor.buscar("medicamentos").ofertas.map { it.referencia }.toSet())
    }
}
