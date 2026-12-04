package arviko.app

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.room.RoomDatabase
import arviko.datos.ArvikoDatabase
import arviko.datos.RepositorioOfertas
import arviko.datos.ServicioImportacion
import kotlinx.coroutines.Dispatchers
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

/** Punto de entrada: una sola base de datos, privada de la app y cifrada (SQLCipher, desde la 0.14). */
class ArvikoApp : Application() {
    val db: ArvikoDatabase by lazy {
        // Base cifrada con SQLCipher (0.14): si viene en claro de una versión anterior, se cifra antes de abrirla.
        BaseCifrada.prepararSiHaceFalta(this)
        Room.databaseBuilder<ArvikoDatabase>(this, getDatabasePath("arviko.db").absolutePath)
            .openHelperFactory(net.zetetic.database.sqlcipher.SupportOpenHelperFactory(BaseCifrada.frase(this)))
            .setQueryCoroutineContext(Dispatchers.IO)
            .addCallback(object : RoomDatabase.Callback() {
                override fun onOpen(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                    db.execSQL("PRAGMA foreign_keys = ON")
                    // Con WAL, NORMAL es seguro ante cierres de la app y escribe bastante más rápido.
                    db.query("PRAGMA synchronous = NORMAL").close()
                    // El diario WAL no pasa de 16 MB en disco tras cada volcado.
                    db.query("PRAGMA journal_size_limit = 16777216").close()
                }
            })
            .build()
    }
    val repositorio by lazy { RepositorioOfertas(db) }
    val tendencias by lazy { arviko.datos.RepositorioTendencias(db) }
    val guardados by lazy { arviko.datos.RepositorioGuardados(db, repositorio) }
    val compras by lazy { arviko.datos.RepositorioCompras(db) }
    /** Ciudad elegida en Buscar y Tendencias (null = todas). Compartida entre pantallas. */
    var ciudad by androidx.compose.runtime.mutableStateOf<String?>(null)
        private set
    fun elegirCiudad(c: String?) { ciudad = c; ajustes.ciudad = c }
    override fun onCreate() { super.onCreate(); ciudad = ajustes.ciudad; arviko.app.ui.Peso.modo = ajustes.modoPeso
        arviko.app.ui.Conversion.modo = ajustes.modoConversion; arviko.app.ui.Conversion.tasaMia = ajustes.tasaMia
        arviko.app.ui.ModoFacil.activo = ajustes.modoFacil }
    val servicio by lazy { ServicioImportacion(db) }
    val bloqueo by lazy { Bloqueo(this) }
    /** Sección abierta en Ajustes (se recuerda al volver). */
    var seccionAjustes by androidx.compose.runtime.mutableStateOf<String?>(null)
    val ajustes by lazy { Ajustes(getSharedPreferences("ajustes", Context.MODE_PRIVATE)) }
    val tareas by lazy { Tareas(this) }
}

/** Preferencias del usuario. Los medicamentos se ocultan por defecto (decisión del proyecto, 2 dic 2026). */
class Ajustes(private val prefs: android.content.SharedPreferences) {
    /** La guía corta de la primera vez ya se vio. */
    var guiaVista: Boolean
        get() = prefs.getBoolean("guia_vista", false)
        set(v) { prefs.edit().putBoolean("guia_vista", v).apply() }

    var ocultarMedicamentos: Boolean
        get() = prefs.getBoolean("ocultar_medicamentos", true)
        set(v) { prefs.edit().putBoolean("ocultar_medicamentos", v).apply() }

    /** Solo se guardan las publicaciones de los últimos N días (60 por defecto). */
    var diasMaximos: Int
        get() = prefs.getInt("dias_maximos", ServicioImportacion.DIAS_MAXIMOS_POR_DEFECTO)
        set(v) { prefs.edit().putInt("dias_maximos", v).apply() }

    /** Oscuro por defecto, como el logo. */
    var tema: arviko.app.ui.ModoTema
        get() = runCatching { arviko.app.ui.ModoTema.valueOf(prefs.getString("tema", null) ?: "OSCURO") }.getOrDefault(arviko.app.ui.ModoTema.OSCURO)
        set(v) { prefs.edit().putString("tema", v.name).apply() }

    var modoConversion: arviko.app.ui.ModoConversion
        get() = runCatching { arviko.app.ui.ModoConversion.valueOf(prefs.getString("modo_conversion", null) ?: "HOY") }.getOrDefault(arviko.app.ui.ModoConversion.HOY)
        set(v) { prefs.edit().putString("modo_conversion", v.name).apply() }
    var tasaMia: Double?
        get() = prefs.getFloat("tasa_mia", -1f).takeIf { it > 0 }?.toDouble()
        set(v) { prefs.edit().putFloat("tasa_mia", (v ?: -1.0).toFloat()).apply() }
    /** Modo fácil: todo más grande (letra y botones). Apagado de fábrica. */
    var modoFacil: Boolean
        get() = prefs.getBoolean("modo_facil", false)
        set(v) { prefs.edit().putBoolean("modo_facil", v).apply() }
    var tamanoLetra: Float
        get() = prefs.getFloat("tamano_letra", 1f)
        set(v) { prefs.edit().putFloat("tamano_letra", v).apply() }

    var modoPeso: arviko.app.ui.ModoPeso
        get() = runCatching { arviko.app.ui.ModoPeso.valueOf(prefs.getString("modo_peso", null) ?: "AUTO") }.getOrDefault(arviko.app.ui.ModoPeso.AUTO)
        set(v) { prefs.edit().putString("modo_peso", v.name).apply() }

    /** Ciudad elegida para buscar y para la tasa; null = todas. */
    var ciudad: String?
        get() = prefs.getString("ciudad", null)
        set(v) { prefs.edit().putString("ciudad", v).apply() }
}
