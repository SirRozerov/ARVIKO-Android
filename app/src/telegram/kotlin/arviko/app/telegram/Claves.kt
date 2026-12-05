package arviko.app.telegram

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import arviko.app.BuildConfig
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Las claves de Telegram (api_id y api_hash) son de cada persona: las crea en my.telegram.org y
 * las pega en la app. Se guardan cifradas con una llave del Keystore de Android, que no sale del
 * teléfono. Así el APK no lleva claves de nadie y se puede publicar. Decisión del proyecto (3 dic 2026).
 */
object Claves {
    data class Par(val apiId: Int, val apiHash: String)

    private const val ALIAS = "arviko-telegram"
    private val HASH = Regex("(?i)\\b([0-9a-f]{32})\\b")

    /** Saca api_id y api_hash de un texto pegado; null si falta alguno (ver [arviko.datos.CodigosTelegram]). */
    fun detectar(texto: String): Par? = arviko.datos.CodigosTelegram.detectar(texto).let { c ->
        val id = c.apiId; val h = c.apiHash
        if (id != null && h != null) Par(id, h) else null
    }

    fun validas(id: String, hash: String): Par? {
        val i = id.trim().toIntOrNull()?.takeIf { it in 10_000..Int.MAX_VALUE } ?: return null
        val h = hash.trim().lowercase().takeIf { HASH.matches(it) } ?: return null
        return Par(i, h)
    }

    /**
     * Clave con la que se conecta: la propia de la persona si la puso; si no, la oficial de ARVIKO
     * (si esta versión la lleva, el APK es el original y Telegram no la ha rechazado).
     */
    fun leer(c: Context): Par? = propias(c) ?: arviko.app.telegram.oficial.ClaveOficial.par(c)

    /** Se está usando la clave oficial (la persona no puso la suya). */
    fun usandoOficial(c: Context): Boolean = propias(c) == null && arviko.app.telegram.oficial.ClaveOficial.par(c) != null

    /** Solo las claves propias de la persona (o las locales de una compilación de pruebas). */
    fun propias(c: Context): Par? {
        val prefs = c.getSharedPreferences("telegram", Context.MODE_PRIVATE)
        val id = prefs.getInt("api_id", 0)
        val hash = prefs.getString("api_hash_c", null)?.let { runCatching { descifrar(it) }.getOrNull() }
        if (id != 0 && hash != null) return Par(id, hash)
        // Compilación local con -Parviko.clavesLocales=true: las claves de local.properties se pasan una
        // vez a las preferencias cifradas; así las versiones publicadas (sin claves) siguen funcionando.
        if (BuildConfig.TG_API_ID == 0 || BuildConfig.TG_API_HASH.isEmpty()) return null
        return Par(BuildConfig.TG_API_ID, BuildConfig.TG_API_HASH).also { runCatching { guardar(c, it) } }
    }

    fun guardar(c: Context, p: Par) {
        c.getSharedPreferences("telegram", Context.MODE_PRIVATE).edit()
            .putInt("api_id", p.apiId).putString("api_hash_c", cifrar(p.apiHash)).apply()
    }

    fun borrar(c: Context) {
        c.getSharedPreferences("telegram", Context.MODE_PRIVATE).edit().remove("api_id").remove("api_hash_c").apply()
    }

    private fun llave(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val g = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        g.init(KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256).build())
        return g.generateKey()
    }

    /** AES-GCM con la llave del Keystore: «iv:datos» en Base64. */
    fun cifrar(texto: String): String = cifrarBytes(texto.toByteArray())
    fun descifrar(s: String): String = String(descifrarBytes(s))

    fun cifrarBytes(datos: ByteArray): String {
        val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, llave()) }
        return Base64.encodeToString(c.iv, Base64.NO_WRAP) + ":" + Base64.encodeToString(c.doFinal(datos), Base64.NO_WRAP)
    }

    fun descifrarBytes(s: String): ByteArray {
        val (iv, datos) = s.split(':', limit = 2)
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, llave(), GCMParameterSpec(128, Base64.decode(iv, Base64.NO_WRAP)))
        return c.doFinal(Base64.decode(datos, Base64.NO_WRAP))
    }
}
