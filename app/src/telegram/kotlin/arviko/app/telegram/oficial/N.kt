package arviko.app.telegram.oficial

import android.content.Context

/**
 * Puente con la biblioteca nativa de la clave oficial (capa 3). Solo existe en las compilaciones con
 * la clave; si no está o falla, devuelve null y la app usa la clave propia de la persona.
 */
internal object N {
    private val cargada: Boolean by lazy { D.n && runCatching { System.loadLibrary("arvk") }.isSuccess }

    /** Registrado en JNI_OnLoad: «api_id:api_hash», o null si el APK no es el original. */
    @JvmStatic private external fun k(c: Context): String?

    fun clave(c: Context): String? = if (cargada) runCatching { k(c) }.getOrNull() else null
}
