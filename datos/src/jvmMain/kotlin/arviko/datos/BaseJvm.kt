package arviko.datos

import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import kotlinx.coroutines.Dispatchers
import java.io.File

/**
 * Apertura de la base en el ordenador (JVM) con el SQLite propio de AndroidX
 * (`BundledSQLiteDriver`). En el ordenador la base NO está cifrada: va en un directorio
 * privado del usuario (ver [BaseJvm.rutaPorDefecto]).
 */
object BaseJvm {
    private val alAbrir = object : RoomDatabase.Callback() {
        override fun onOpen(connection: SQLiteConnection) {
            connection.execSQL("PRAGMA foreign_keys = ON")
        }
    }

    fun abrir(archivo: File): ArvikoDatabase {
        archivo.parentFile?.mkdirs()
        return Room.databaseBuilder<ArvikoDatabase>(name = archivo.absolutePath)
            .setDriver(BundledSQLiteDriver())
            .setQueryCoroutineContext(Dispatchers.IO)
            .addCallback(alAbrir)
            .build()
    }

    fun enMemoria(): ArvikoDatabase =
        Room.inMemoryDatabaseBuilder<ArvikoDatabase>()
            .setDriver(BundledSQLiteDriver())
            .setQueryCoroutineContext(Dispatchers.IO)
            .addCallback(alAbrir)
            .build()

    /** `~/.local/share/arviko/arviko.db` (respeta `XDG_DATA_HOME`). */
    fun rutaPorDefecto(): File {
        val base = System.getenv("XDG_DATA_HOME")?.takeIf { it.isNotBlank() }?.let(::File)
            ?: File(System.getProperty("user.home"), ".local/share")
        return File(base, "arviko/arviko.db")
    }
}
