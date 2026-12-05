package arviko.app

import arviko.datos.Actualizaciones
import arviko.datos.ApkPublicado
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Algo salió mal al buscar la versión; [mensaje] se muestra tal cual a la persona. */
class ErrorActualizacion(mensaje: String) : Exception(mensaje)

/**
 * «Descargar la versión nueva» (decisión del proyecto, 5 dic 2026): la app ya NO descarga ni instala
 * APK. Sin el permiso «instalar apps» (Google Play Protect lo trataba como una app que baja otras
 * apps), solo busca el enlace directo del APK de la versión publicada en este repositorio y lo abre
 * en el navegador. El navegador lo descarga y Android lo instala como cualquier descarga.
 * Sin datos del usuario: una petición GET a la lista pública de versiones.
 */
object Actualizador {
    /** Vuelve a pedir la lista de versiones y busca el APK de [version] (null: no lo hay o falta su huella). */
    suspend fun apkDe(version: String): ApkPublicado? = withContext(Dispatchers.IO) {
        val (codigo, cuerpo) = pedirLanzamientos()
        if (codigo !in 200..299) throw ErrorActualizacion("No se pudo hablar con GitHub. Prueba más tarde.")
        Actualizaciones.apkDe(cuerpo, version)
    }
}
