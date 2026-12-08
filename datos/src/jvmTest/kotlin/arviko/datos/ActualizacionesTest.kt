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

    private val sha = "ab".repeat(32)
    /** Lista de GitHub simulada; [notas] va tal cual dentro del JSON (los saltos de línea, como \\n). */
    private fun conApk(url: String = "https://github.com/SirRozerov/ARVIKO-Android/releases/download/v0.18.0-prueba/ARVIKO-Shop-beta-0.18.0.apk",
                       notas: String = "Mejoras\\n\\n**SHA-256:** `$sha`", tamano: Long = 98_000_000) =
        """[{"tag_name":"v0.18.0-prueba","draft":false,"body":"$notas",""" +
            """"assets":[{"name":"ARVIKO-Shop-beta-0.18.0.apk","size":$tamano,"browser_download_url":"$url"}]}]"""

    @Test fun `apk de la version con su huella`() {
        val a = Actualizaciones.apkDe(conApk(), "0.18.0-prueba")!!
        assertEquals(sha, a.sha256)
        assertEquals(98_000_000, a.bytes)
        assertTrue(a.url.startsWith("https://github.com/${Actualizaciones.REPOSITORIO_ANTERIOR}/releases/download/"))
    }

    @Test fun `sin huella, de otro sitio o demasiado grande no se descarga`() {
        assertEquals(null, Actualizaciones.apkDe(conApk(notas = "Sin huella"), "0.18.0-prueba"))
        assertEquals(null, Actualizaciones.apkDe(conApk(url = "https://ejemplo.com/ARVIKO-Shop-beta-0.18.0.apk"), "0.18.0-prueba"))
        assertEquals(null, Actualizaciones.apkDe(conApk(url = "https://github.com/OtraPersona/ARVIKO-Android/releases/download/x/ARVIKO-Shop.apk"), "0.18.0-prueba"))
        assertEquals(null, Actualizaciones.apkDe(conApk(tamano = 900_000_000), "0.18.0-prueba"))
        assertEquals(null, Actualizaciones.apkDe(conApk(), "0.19.0-prueba"))
        assertEquals(null, Actualizaciones.apkDe("no es json", "0.18.0-prueba"))
    }

    /** Desde la 0.20 la versión es normal (sin «-prueba» ni prerelease): las versiones viejas la encuentran igual. */
    @Test fun `una 0_19 de prueba encuentra la 0_20 normal y su apk`() {
        val lista = """[
          {"tag_name":"v0.20.0","html_url":"https://github.com/SirRozerov/ARVIKO-Android/releases/tag/v0.20.0","draft":false,"prerelease":false,
           "body":"**SHA-256:** `$sha`","assets":[{"name":"ARVIKO-Shop-0.20.0.apk","size":27000000,
           "browser_download_url":"https://github.com/SirRozerov/ARVIKO-Android/releases/download/v0.20.0/ARVIKO-Shop-0.20.0.apk"}]},
          {"tag_name":"v0.19.0-prueba","html_url":"https://github.com/SirRozerov/ARVIKO-Android/releases/tag/v0.19.0-prueba","draft":false,"prerelease":true}
        ]"""
        val nueva = Actualizaciones.interpretar(200, lista, "0.19.0-prueba") as EstadoActualizacion.Nueva
        assertEquals("0.20.0", nueva.version)
        assertEquals(27000000, Actualizaciones.apkDe(lista, nueva.version)!!.bytes)
        assertEquals(EstadoActualizacion.AlDia, Actualizaciones.interpretar(200, lista, "0.20.0"))
    }

    @Test fun `vale el nombre nuevo del repositorio y el anterior, no otros`() {
        val nueva = "https://github.com/SirRozerov/ARVIKO-Shop/releases/download/v0.21.0/ARVIKO-Shop-0.21.0.apk"
        assertEquals(nueva, Actualizaciones.apkDe(conApk(url = nueva), "0.18.0-prueba")?.url)
        assertEquals("https://github.com/SirRozerov/ARVIKO-Shop/releases/tag/v0.21.0",
            Actualizaciones.enlaceSeguro("https://github.com/SirRozerov/ARVIKO-Shop/releases/tag/v0.21.0"))
        assertEquals("https://github.com/SirRozerov/ARVIKO-Android/releases/tag/v0.20.0",
            Actualizaciones.enlaceSeguro("https://github.com/SirRozerov/ARVIKO-Android/releases/tag/v0.20.0"))
        assertEquals(Actualizaciones.URL_LANZAMIENTOS, Actualizaciones.enlaceSeguro("https://github.com/OtraPersona/ARVIKO-Shop/releases/tag/v1"))
        assertEquals("https://github.com/SirRozerov/ARVIKO-Shop/releases", Actualizaciones.URL_LANZAMIENTOS)
    }
}
