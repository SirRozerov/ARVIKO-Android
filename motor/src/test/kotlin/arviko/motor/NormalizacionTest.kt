package arviko.motor

import arviko.motor.normalizacion.Canonizador
import arviko.motor.normalizacion.Corrector
import arviko.motor.normalizacion.Texto
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class NormalizacionTest {
    private val canonizador = Canonizador()

    @Test fun `quita acentos emojis y puntuacion pero conserva la enie y los decimales`() {
        assertEquals("piña y ñame a 2,5 kg", Texto.normalizar("🍍 Piña y Ñame, a 2,5 kg!!!"))
    }

    @Test fun `conserva saltos de linea y convierte vinetas en lineas`() {
        assertEquals("arroz 5 kg\naceite 1 l", Texto.normalizar("• Arroz 5 kg\n• Aceite 1 L"))
    }

    @Test fun `texto vacio o solo emojis da cadena vacia`() {
        assertEquals("", Texto.normalizar("   "))
        assertEquals("", Texto.normalizar("🔥🔥🔥"))
    }

    @Test fun `canoniza con error ortografico explicito`() {
        assertEquals("pechuga de pollo", canonizador.detectar(Texto.normalizar("pehcuga 1kg"))?.canonico)
        assertEquals("aceite", canonizador.detectar(Texto.normalizar("aseite 1 L"))?.canonico)
    }

    @Test fun `prefiere la coincidencia mas larga`() {
        assertEquals("pechuga de pollo", canonizador.detectar("pechuga de pollo 1 kg")?.canonico)
        assertEquals("leche en polvo", canonizador.detectar("leche en polvo 1 kg")?.canonico)
    }

    @Test fun `conserva la variedad que distingue el producto`() {
        assertEquals("frijoles negro", canonizador.detectar("frijoles negros 1 lb")?.canonico)
        assertEquals("frijoles colorado", canonizador.detectar("frijol colorado")?.canonico)
        assertEquals("frijoles", canonizador.detectar("frijoles 1 lb")?.canonico)
    }

    @Test fun `regresion - refrigerador se reconoce (en Python la clave tenia un espacio)`() {
        assertEquals("refrigerador", canonizador.detectar("refrigerador 80000 cup")?.canonico)
        assertEquals("refrigerador", canonizador.detectar("nevera nueva")?.canonico)
    }

    @Test fun `regresion - esparrago no se convierte en pasta`() {
        assertNull(canonizador.detectar("esparrago 200 cup"))
    }

    @Test fun `tolera errores por distancia en palabras largas`() {
        assertEquals("detergente", canonizador.detectar("detergemte en polvo")?.canonico)
        assertEquals("salchichas", canonizador.detectar("salchichass")?.canonico)
    }

    @Test fun `no corrige palabras cortas por distancia`() {
        // «pan» y «ron» están a un error de distancia: no se adivinan.
        assertEquals("pan", Corrector(setOf("pan", "ron")).corregir("pan"))
        assertEquals("pon", Corrector(setOf("pan", "ron")).corregir("pon"))
    }

    @Test fun `en caso de empate no adivina`() {
        val c = Corrector(setOf("casaaa", "cosaaa"))
        assertEquals("cxsaaa", c.corregir("cxsaaa"))
    }

    @Test fun `distancia de Damerau cuenta la transposicion como un error`() {
        assertEquals(1, Corrector.damerauLevenshtein("acetie", "aceite"))
        assertEquals(3, Corrector.damerauLevenshtein("kitten", "sitting"))
    }
}
