package arviko.app

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Base de datos cifrada con SQLCipher (etapa 3, 3 dic 2026). La clave es aleatoria (32 bytes),
 * se guarda cifrada con una llave del Keystore de Android y nunca sale del teléfono en claro.
 * La copia de seguridad lleva el archivo cifrado tal cual más esa clave protegida con la
 * contraseña que elige la persona: sin la contraseña, la copia no se puede abrir.
 */
object BaseCifrada {
    private const val ALIAS = "arviko-base"
    private const val PREF = "clave_base_c"
    private val MAGICO = "ARVIKOC1".toByteArray(Charsets.US_ASCII)

    @Volatile private var cargada = false
    fun cargarLibreria() { if (!cargada) { System.loadLibrary("sqlcipher"); cargada = true } }

    private fun prefs(c: Context) = c.getSharedPreferences("seguridad", Context.MODE_PRIVATE)

    /** Frase de paso de la base (la clave aleatoria en hexadecimal). La crea la primera vez. */
    /**
     * Los datos no se pudieron descifrar y se empezó de cero (se avisa una vez en pantalla).
     * Pasa si una herramienta de «cambiar de teléfono» copió los archivos: la llave del chip de
     * seguridad no viaja con ellos.
     */
    var reiniciada by androidx.compose.runtime.mutableStateOf(false)

    @Synchronized fun frase(c: Context): ByteArray {
        prefs(c).getString(PREF, null)?.let { guardada ->
            runCatching { return descifrar(guardada) }
            apartarIlegible(c)
        }
        val k = ByteArray(32).also { SecureRandom().nextBytes(it) }
        val hex = k.joinToString("") { "%02x".format(it) }.toByteArray(Charsets.US_ASCII)
        guardarFrase(c, hex)
        return hex
    }

    /**
     * No se borra nada: la base que no se puede abrir se aparta con otro nombre (por si la llave
     * vuelve, p. ej. tras un fallo pasajero del teléfono) y se empieza con una base nueva.
     */
    private fun apartarIlegible(c: Context) {
        val f = c.getDatabasePath("arviko.db")
        val marca = System.currentTimeMillis()
        listOf("", "-wal", "-shm", "-journal").forEach { suf ->
            val a = File(f.path + suf)
            if (a.exists()) a.renameTo(File(f.parentFile, "arviko-no-legible-$marca.db$suf"))
        }
        prefs(c).edit().remove(PREF).putBoolean("reiniciada", true).commit()
        reiniciada = true
    }

    /** Ya se mostró el aviso de datos reiniciados. */
    fun avisoVisto(c: Context) { prefs(c).edit().remove("reiniciada").apply(); reiniciada = false }
    fun hayAviso(c: Context) = prefs(c).getBoolean("reiniciada", false)

    private fun guardarFrase(c: Context, hex: ByteArray) { prefs(c).edit().putString(PREF, cifrar(hex)).commit() }

    fun esSqliteEnClaro(f: File): Boolean = f.isFile && f.length() >= 16 &&
        f.inputStream().use { s -> ByteArray(16).also { s.read(it) } }.let { String(it, Charsets.US_ASCII).startsWith("SQLite format 3") }

    /**
     * Si la base aún está en claro (versiones anteriores o copia antigua restaurada), la cifra con
     * sqlcipher_export y sustituye el archivo. Hay que llamarla antes de abrir Room.
     */
    @Synchronized fun prepararSiHaceFalta(c: Context) {
        cargarLibreria()
        val f = c.getDatabasePath("arviko.db")
        if (!esSqliteEnClaro(f)) return
        val tmp = File(f.parentFile, "arviko-cifrada.tmp")
        tmp.delete()
        val clave = String(frase(c), Charsets.US_ASCII)
        val db = net.zetetic.database.sqlcipher.SQLiteDatabase.openDatabase(f.path, ByteArray(0), null,
            net.zetetic.database.sqlcipher.SQLiteDatabase.OPEN_READWRITE, null, null)
        try {
            db.rawQuery("PRAGMA wal_checkpoint(TRUNCATE)", null).use { it.moveToFirst() }
            val version = db.version
            db.execSQL("ATTACH DATABASE '${tmp.path}' AS cifrada KEY '$clave'")
            db.rawQuery("SELECT sqlcipher_export('cifrada')", null).use { it.moveToFirst() }
            db.execSQL("PRAGMA cifrada.user_version = $version")
            db.execSQL("DETACH DATABASE cifrada")
        } finally { db.close() }
        listOf("-wal", "-shm", "-journal").forEach { File(f.path + it).delete() }
        if (!tmp.renameTo(f)) { tmp.copyTo(f, overwrite = true); tmp.delete() }
    }

    // --- Copia de seguridad con contraseña ---------------------------------------------

    /** Escribe la copia: cabecera + clave de la base protegida con la contraseña + base cifrada. */
    fun escribirCopia(c: Context, base: File, contrasena: CharArray, salida: OutputStream) {
        val sal = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val cifrador = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, desdeContrasena(contrasena, sal)) }
        val envuelta = cifrador.doFinal(frase(c))
        DataOutputStream(salida).apply {
            write(MAGICO); write(sal); write(cifrador.iv); writeInt(envuelta.size); write(envuelta)
            base.inputStream().use { it.copyTo(this) }
            flush()
        }
    }

    sealed interface Copia {
        /** Copia de antes de la 0.14: una base en claro (se cifra al abrir). */
        data object EnClaro : Copia
        data object Cifrada : Copia
        data object Desconocida : Copia
    }

    fun tipoDeCopia(cabecera: ByteArray): Copia = when {
        cabecera.size >= 8 && cabecera.copyOf(8).contentEquals(MAGICO) -> Copia.Cifrada
        String(cabecera, Charsets.US_ASCII).startsWith("SQLite format 3") -> Copia.EnClaro
        else -> Copia.Desconocida
    }

    /**
     * Lee una copia cifrada: comprueba la contraseña, deja la base en [destino] y adopta su clave.
     * @return false si la contraseña no es correcta (no se toca nada).
     */
    fun leerCopia(c: Context, entrada: InputStream, contrasena: CharArray, destino: File): Boolean {
        val d = DataInputStream(entrada)
        val magico = ByteArray(8).also { d.readFully(it) }
        require(magico.contentEquals(MAGICO)) { "Ese archivo no es una copia de ARVIKO." }
        val sal = ByteArray(16).also { d.readFully(it) }
        val iv = ByteArray(12).also { d.readFully(it) }
        val envuelta = ByteArray(d.readInt().also { require(it in 1..1024) }).also { d.readFully(it) }
        val hex = runCatching {
            Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.DECRYPT_MODE, desdeContrasena(contrasena, sal), GCMParameterSpec(128, iv)) }
                .doFinal(envuelta)
        }.getOrNull() ?: return false
        val tmp = File(destino.parentFile, "restaurar.tmp")
        tmp.outputStream().use { d.copyTo(it) }
        listOf("-wal", "-shm", "-journal").forEach { File(destino.path + it).delete() }
        if (!tmp.renameTo(destino)) { tmp.copyTo(destino, overwrite = true); tmp.delete() }
        guardarFrase(c, hex)
        return true
    }

    private fun desdeContrasena(p: CharArray, sal: ByteArray): SecretKey =
        SecretKeySpec(SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(PBEKeySpec(p, sal, 210_000, 256)).encoded, "AES")

    /** Texto cifrado con la llave del Keystore (para guardar en preferencias); null si falla. */
    fun cifrarTexto(t: String): String? = runCatching { cifrar(t.toByteArray(Charsets.UTF_8)) }.getOrNull()
    fun descifrarTexto(s: String): String? = runCatching { String(descifrar(s), Charsets.UTF_8) }.getOrNull()

    // --- Keystore ------------------------------------------------------------------------
    private fun llave(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val g = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        g.init(KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setKeySize(256).build())
        return g.generateKey()
    }

    private fun cifrar(datos: ByteArray): String {
        val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, llave()) }
        return Base64.encodeToString(c.iv, Base64.NO_WRAP) + ":" + Base64.encodeToString(c.doFinal(datos), Base64.NO_WRAP)
    }

    private fun descifrar(s: String): ByteArray {
        val (iv, datos) = s.split(':', limit = 2)
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, llave(), GCMParameterSpec(128, Base64.decode(iv, Base64.NO_WRAP)))
        return c.doFinal(Base64.decode(datos, Base64.NO_WRAP))
    }
}
