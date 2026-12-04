package arviko.datos

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** «Buscar actualizaciones» con respuestas de GitHub simuladas (sin red). */
class ActualizacionesTest {
    private val lista = """[
      {"tag_name":"v0.9.1-prueba","html_url":"https://github.com/SirRozerov/ARVIKO-Android/releases/tag/v0.9.1-prueba","draft":false,"prerelease":true},
      {"tag_name":"v0.9.10-prueba","html_url":"https://github.com/SirRozerov/ARVIKO-Android/releases/tag/v0.9.10-prueba","draft":false,"prerelease":true},
      {"tag_name":"v1.0.0","html_url":"https://github.com/SirRozerov/ARVIKO-Android/releases/tag/v1.0.0","draft":true,"prerelease":false}
    ]"""

    @Test fun `compara versiones como numeros`() {
        assertTrue(Actualizaciones.esPosterior("v0.9.10-prueba", "0.9.9-prueba"))
        assertEquals(false, Actualizaciones.esPosterior("0.9.3", "0.9.3-prueba"))
        assertEquals(false, Actualizaciones.esPosterior("0.9.2", "0.9.3"))
    }

    @Test fun `hay version nueva y se ignoran los borradores`() {
        assertEquals(EstadoActualizacion.Nueva("0.9.10-prueba", "https://github.com/SirRozerov/ARVIKO-Android/releases/tag/v0.9.10-prueba"),
            Actualizaciones.interpretar(200, lista, "0.9.3-prueba"))
    }

    @Test fun `solo se abren enlaces de este repositorio`() {
        val trampa = """[{"tag_name":"v9.0.0","html_url":"https://ejemplo-malo.com/apk","draft":false}]"""
        assertEquals(EstadoActualizacion.Nueva("9.0.0", Actualizaciones.URL_LANZAMIENTOS), Actualizaciones.interpretar(200, trampa, "0.9.3"))
    }

    @Test fun `al dia, repositorio privado y respuestas raras`() {
        assertEquals(EstadoActualizacion.AlDia, Actualizaciones.interpretar(200, lista, "0.9.10-prueba"))
        assertTrue(Actualizaciones.interpretar(404, "{}", "0.9.3") is EstadoActualizacion.NoSePudo)
        assertTrue(Actualizaciones.interpretar(200, "<html>", "0.9.3") is EstadoActualizacion.NoSePudo)
        assertEquals(EstadoActualizacion.AlDia, Actualizaciones.interpretar(200, "[]", "0.9.3"))
    }
}
