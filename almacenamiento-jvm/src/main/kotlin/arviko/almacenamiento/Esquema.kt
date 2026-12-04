package arviko.almacenamiento

/**
 * Esquema SQLite de referencia para ARVIKO.
 *
 * Es un PROTOTIPO JVM del modelo que después se declarará con Room en Android.
 * Se ha elegido FTS4 (y no FTS5) porque es lo que Room soporta con anotaciones
 * (`@Fts4`). El texto que se indexa ya llega normalizado por el motor (minúsculas,
 * sin acentos), así que no dependemos de `remove_diacritics` del tokenizador, cuyo
 * comportamiento varía con la versión de SQLite del dispositivo.
 *
 * Los triggers de sincronización FTS imitan los que Room genera para
 * `@Fts4(contentEntity = MensajeEntity::class)`.
 */
object Esquema {
    const val VERSION = 1

    val SENTENCIAS: List<String> = listOf(
        """
        CREATE TABLE IF NOT EXISTS grupo (
            id INTEGER PRIMARY KEY,
            -- En el futuro: chat_id de TDLib. Nulo para datos importados o de prueba.
            chat_id_origen INTEGER UNIQUE,
            nombre TEXT NOT NULL,
            seleccionado INTEGER NOT NULL DEFAULT 0,
            protegido INTEGER NOT NULL DEFAULT 0
        )
        """,
        """
        CREATE TABLE IF NOT EXISTS mensaje (
            id INTEGER PRIMARY KEY,
            grupo_id INTEGER NOT NULL REFERENCES grupo(id) ON DELETE CASCADE,
            mensaje_id_origen INTEGER NOT NULL,
            fecha_dia INTEGER,                 -- días desde 1970-01-01 (LocalDate.toEpochDay)
            texto_normalizado TEXT NOT NULL,   -- solo lo necesario para buscar; sin remitente
            huella TEXT NOT NULL,              -- SHA-256 del texto normalizado (detectar ediciones)
            editado INTEGER NOT NULL DEFAULT 0,
            UNIQUE (grupo_id, mensaje_id_origen)
        )
        """,
        "CREATE INDEX IF NOT EXISTS idx_mensaje_grupo_fecha ON mensaje(grupo_id, fecha_dia)",
        "CREATE INDEX IF NOT EXISTS idx_mensaje_fecha ON mensaje(fecha_dia)",
        """
        CREATE TABLE IF NOT EXISTS oferta (
            id INTEGER PRIMARY KEY,
            mensaje_id INTEGER NOT NULL REFERENCES mensaje(id) ON DELETE CASCADE,
            indice INTEGER NOT NULL,           -- posición dentro de una publicación con varios productos
            producto TEXT NOT NULL,
            categoria TEXT NOT NULL,
            reconocido INTEGER NOT NULL,
            precio REAL,
            moneda TEXT,
            confianza_precio TEXT,
            cantidad_base REAL,
            unidad_base TEXT,
            precio_unitario REAL,
            disponibilidad TEXT NOT NULL,
            cluster_id INTEGER,
            UNIQUE (mensaje_id, indice)
        )
        """,
        "CREATE INDEX IF NOT EXISTS idx_oferta_producto ON oferta(producto, moneda, precio_unitario)",
        "CREATE INDEX IF NOT EXISTS idx_oferta_categoria ON oferta(categoria)",
        "CREATE INDEX IF NOT EXISTS idx_oferta_cluster ON oferta(cluster_id)",
        // Índice de texto completo con contenido externo (no duplica el texto).
        "CREATE VIRTUAL TABLE IF NOT EXISTS mensaje_fts USING fts4(content=`mensaje`, texto_normalizado)",
        """
        CREATE TRIGGER IF NOT EXISTS mensaje_fts_bu BEFORE UPDATE ON mensaje BEGIN
            DELETE FROM mensaje_fts WHERE docid = OLD.rowid;
        END
        """,
        """
        CREATE TRIGGER IF NOT EXISTS mensaje_fts_bd BEFORE DELETE ON mensaje BEGIN
            DELETE FROM mensaje_fts WHERE docid = OLD.rowid;
        END
        """,
        """
        CREATE TRIGGER IF NOT EXISTS mensaje_fts_au AFTER UPDATE ON mensaje BEGIN
            INSERT INTO mensaje_fts(docid, texto_normalizado) VALUES (NEW.rowid, NEW.texto_normalizado);
        END
        """,
        """
        CREATE TRIGGER IF NOT EXISTS mensaje_fts_ai AFTER INSERT ON mensaje BEGIN
            INSERT INTO mensaje_fts(docid, texto_normalizado) VALUES (NEW.rowid, NEW.texto_normalizado);
        END
        """,
    )
}
