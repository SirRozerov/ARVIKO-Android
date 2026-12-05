package arviko.app.telegram.oficial

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import arviko.app.telegram.Claves
import java.security.MessageDigest

/**
 * Clave oficial de ARVIKO Shop (decisión del proyecto, 4 dic 2026). Para que nadie tenga que crear
 * sus propias claves en my.telegram.org. Capas:
 * 1. Solo entra al compilar, desde un archivo fuera del repositorio (ver app/build.gradle.kts).
 * 2. Va enmascarada y desordenada en una cabecera generada al compilar.
 * 3. Vive en la biblioteca nativa ([N]), que comprueba la firma del APK antes de darla.
 * 4. Solo se usa si el APK está firmado con la llave de ARVIKO: un APK modificado y vuelto a firmar
 *    no la usa y pide la clave propia.
 * 5. Si Telegram la rechaza (bloqueada o inválida), se marca y la app guía a poner la clave propia.
 * Nada de esto la hace imposible de sacar (la app tiene que dársela a Telegram), solo mucho más difícil.
 */
object ClaveOficial {
    /** SHA-256 del certificado de firma de ARVIKO (público: sale en cada versión publicada). */
    private const val FIRMA = "d958ddfb07c96717eb9977bd4cb77f1bd8e45a6d4f61fd897f93914f6c970d38"

    /** Esta compilación lleva clave oficial. */
    val incluida: Boolean get() = D.n

    /** La clave oficial que se puede usar ahora, o null (no incluida, APK modificado o rechazada). */
    fun par(c: Context): Claves.Par? {
        if (!incluida || !firmaOriginal(c)) return null
        val p = reconstruir(c) ?: return null
        if (rechazada(c, p.apiId) || desactivada(c)) return null
        return p
    }

    private fun reconstruir(c: Context): Claves.Par? = N.clave(c)?.split(':')?.takeIf { it.size == 2 }
        ?.let { (id, hash) -> Claves.validas(id, hash) }

    /** El APK está firmado con la llave de ARVIKO (si no, alguien lo modificó). */
    fun firmaOriginal(c: Context): Boolean = runCatching {
        val firmas = if (Build.VERSION.SDK_INT >= 28) {
            val info = c.packageManager.getPackageInfo(c.packageName, PackageManager.GET_SIGNING_CERTIFICATES).signingInfo
                ?: return@runCatching false
            // Con varias firmas a la vez no se acepta (ARVIKO firma con una sola llave).
            if (info.hasMultipleSigners()) return@runCatching false
            info.signingCertificateHistory
        } else {
            @Suppress("DEPRECATION")
            c.packageManager.getPackageInfo(c.packageName, PackageManager.GET_SIGNATURES).signatures
        } ?: return@runCatching false
        firmas.isNotEmpty() && firmas.all { s ->
            MessageDigest.getInstance("SHA-256").digest(s.toByteArray()).joinToString("") { "%02x".format(it) } == FIRMA
        }
    }.getOrDefault(false)

    /** Telegram rechazó esta clave (api_id): no se vuelve a usar hasta que una versión nueva traiga otra. */
    fun marcarRechazada(c: Context) {
        val p = reconstruir(c) ?: return
        c.getSharedPreferences("telegram", Context.MODE_PRIVATE).edit().putInt("oficial_rechazada", p.apiId).apply()
    }

    /** La persona eligió usar sus propias claves (Ajustes → Telegram → Opciones avanzadas). */
    fun desactivar(c: Context) {
        c.getSharedPreferences("telegram", Context.MODE_PRIVATE).edit().putBoolean("oficial_desactivada", true).apply()
    }

    private fun desactivada(c: Context) = c.getSharedPreferences("telegram", Context.MODE_PRIVATE).getBoolean("oficial_desactivada", false)

    private fun rechazada(c: Context, apiId: Int) =
        c.getSharedPreferences("telegram", Context.MODE_PRIVATE).getInt("oficial_rechazada", 0) == apiId

    /** Errores de Telegram que significan que la clave ya no sirve (no los de demasiadas peticiones del usuario). */
    fun esRechazo(mensaje: String?): Boolean =
        mensaje != null && Regex("API_ID_INVALID|API_ID_PUBLISHED_FLOOD|API_KEY_INVALID|APP_ID_INVALID").containsMatchIn(mensaje)
}
