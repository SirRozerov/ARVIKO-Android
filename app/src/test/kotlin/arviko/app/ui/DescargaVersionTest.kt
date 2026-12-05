package arviko.app.ui

import org.junit.Assert.assertTrue
import org.junit.Test

/** «Descargar la versión nueva» sin permiso de instalar apps (5 dic 2026). */
class DescargaVersionTest {
    @Test fun los_pasos_explican_la_descarga_y_play_protect() {
        val t = pasosDescarga("28 MB")
        assertTrue("28 MB" in t)
        assertTrue("Descargas" in t)
        assertTrue("Instalar de todos modos" in t)
    }
}
