package arviko.datos

import androidx.room.Database
import androidx.room.RoomDatabase
import arviko.datos.entidades.AlertaEntidad
import arviko.datos.entidades.BusquedaGuardadaEntidad
import arviko.datos.entidades.ElementoListaEntidad
import arviko.datos.entidades.OfertaOcultaEntidad
import arviko.datos.entidades.FavoritoEntidad
import arviko.datos.entidades.GrupoEntidad
import arviko.datos.entidades.ImportacionEntidad
import arviko.datos.entidades.MensajeEntidad
import arviko.datos.entidades.MensajeFts
import arviko.datos.entidades.OfertaEntidad
import arviko.datos.entidades.PosibleDuplicadoEntidad
import arviko.datos.entidades.ProductoEntidad

@Database(
    entities = [GrupoEntidad::class, ImportacionEntidad::class, MensajeEntidad::class, MensajeFts::class,
        ProductoEntidad::class, OfertaEntidad::class, PosibleDuplicadoEntidad::class, FavoritoEntidad::class,
        BusquedaGuardadaEntidad::class, ElementoListaEntidad::class, AlertaEntidad::class, OfertaOcultaEntidad::class,
        arviko.datos.entidades.AparicionEntidad::class],
    version = 9,
    exportSchema = true,
    // 2 (0.5): columna mensaje.detalles. Se rellena al importar o con «Recalcular».
    // 3 (0.6): columna grupo.ciudad.
    // 4 (0.8): tablas favorito y busqueda_guardada.
    autoMigrations = [androidx.room.AutoMigration(from = 1, to = 2), androidx.room.AutoMigration(from = 2, to = 3),
        androidx.room.AutoMigration(from = 3, to = 4), androidx.room.AutoMigration(from = 4, to = 5),
        androidx.room.AutoMigration(from = 5, to = 6),
        androidx.room.AutoMigration(from = 6, to = 7),
        androidx.room.AutoMigration(from = 7, to = 8),
        androidx.room.AutoMigration(from = 8, to = 9)],
    // 5 (0.10): lista de la compra, alertas de precio y ofertas ocultas.
)
abstract class ArvikoDatabase : RoomDatabase() {
    abstract fun dao(): ArvikoDao
}

// Nota: con un solo destino JVM, KSP trata el módulo como no multiplataforma y no admite
// `expect object ...Constructor`; en JVM Room localiza `ArvikoDatabase_Impl` por reflexión.
// Al añadir androidTarget() habrá que volver a `@ConstructedBy` (ver docs/DATOS.md).
