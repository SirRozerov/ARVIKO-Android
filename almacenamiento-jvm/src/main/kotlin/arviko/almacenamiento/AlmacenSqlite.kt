package arviko.almacenamiento

import arviko.motor.extraccion.ExtractorOfertas
import arviko.motor.modelo.Publicacion
import arviko.motor.normalizacion.Privacidad
import arviko.motor.normalizacion.Texto
import java.security.MessageDigest
import java.sql.Connection
import java.sql.DriverManager
import java.time.LocalDate

/** Fila de resultado de una búsqueda en el almacén. */
data class FilaOferta(
    val ofertaId: Long,
    val grupo: String,
    val mensajeIdOrigen: Long,
    val fecha: LocalDate?,
    val producto: String,
    val precio: Double?,
    val moneda: String?,
    val precioUnitario: Double?,
    val unidadBase: String?,
    val disponibilidad: String,
)

/**
 * Almacén SQLite (JVM) que valida el diseño de datos de ARVIKO antes de Room.
 * Operaciones cubiertas: alta y edición de mensajes (re-extracción), borrado,
 * desactivar un grupo, marcar un grupo como protegido, retención y búsqueda FTS.
 */
class AlmacenSqlite private constructor(private val conexion: Connection) : AutoCloseable {
    private val extractor = ExtractorOfertas()

    companion object {
        /** `ruta = ":memory:"` para pruebas. */
        fun abrir(ruta: String): AlmacenSqlite {
            val c = DriverManager.getConnection("jdbc:sqlite:$ruta")
            c.createStatement().use { st ->
                st.execute("PRAGMA foreign_keys = ON")
                Esquema.SENTENCIAS.forEach { st.execute(it.trimIndent()) }
                st.execute("PRAGMA user_version = ${Esquema.VERSION}")
            }
            return AlmacenSqlite(c)
        }

        fun huella(texto: String): String =
            MessageDigest.getInstance("SHA-256").digest(texto.toByteArray()).joinToString("") { "%02x".format(it) }
    }

    fun crearGrupo(nombre: String, chatIdOrigen: Long? = null, seleccionado: Boolean = true): Long =
        conexion.prepareStatement("INSERT INTO grupo(chat_id_origen, nombre, seleccionado) VALUES (?, ?, ?)",
            java.sql.Statement.RETURN_GENERATED_KEYS).use { ps ->
            if (chatIdOrigen == null) ps.setNull(1, java.sql.Types.INTEGER) else ps.setLong(1, chatIdOrigen)
            ps.setString(2, nombre); ps.setInt(3, if (seleccionado) 1 else 0)
            ps.executeUpdate()
            ps.generatedKeys.use { it.next(); it.getLong(1) }
        }

    /**
     * Inserta o actualiza un mensaje. Si el texto no cambió (misma huella) no hace nada.
     * Si cambió (edición), reemplaza el texto y vuelve a extraer las ofertas: no se
     * conservan versiones anteriores.
     * @return número de ofertas guardadas, o -1 si se ignoró (grupo protegido o no seleccionado).
     */
    fun guardarMensaje(grupoId: Long, mensajeIdOrigen: Long, fecha: LocalDate?, textoOriginal: String): Int {
        if (!grupoAdmiteDatos(grupoId)) return -1
        // Se extrae del texto completo, pero solo se guarda el texto sin datos de contacto de terceros.
        val normalizado = Texto.normalizar(Privacidad.depurar(textoOriginal))
        val h = huella(normalizado)
        return transaccion {
            val existente = conexion.prepareStatement("SELECT id, huella FROM mensaje WHERE grupo_id = ? AND mensaje_id_origen = ?").use { ps ->
                ps.setLong(1, grupoId); ps.setLong(2, mensajeIdOrigen)
                ps.executeQuery().use { rs -> if (rs.next()) rs.getLong(1) to rs.getString(2) else null }
            }
            val mensajeId: Long = when {
                existente == null -> conexion.prepareStatement(
                    "INSERT INTO mensaje(grupo_id, mensaje_id_origen, fecha_dia, texto_normalizado, huella) VALUES (?,?,?,?,?)",
                    java.sql.Statement.RETURN_GENERATED_KEYS).use { ps ->
                    ps.setLong(1, grupoId); ps.setLong(2, mensajeIdOrigen)
                    if (fecha == null) ps.setNull(3, java.sql.Types.INTEGER) else ps.setLong(3, fecha.toEpochDay())
                    ps.setString(4, normalizado); ps.setString(5, h)
                    ps.executeUpdate()
                    ps.generatedKeys.use { it.next(); it.getLong(1) }
                }
                existente.second == h -> return@transaccion contarOfertas(existente.first)
                else -> {
                    conexion.prepareStatement("UPDATE mensaje SET texto_normalizado = ?, huella = ?, editado = 1 WHERE id = ?").use { ps ->
                        ps.setString(1, normalizado); ps.setString(2, h); ps.setLong(3, existente.first); ps.executeUpdate()
                    }
                    conexion.prepareStatement("DELETE FROM oferta WHERE mensaje_id = ?").use { it.setLong(1, existente.first); it.executeUpdate() }
                    existente.first
                }
            }
            val ofertas = extractor.extraer(Publicacion(mensajeIdOrigen.toString(), "", fecha, textoOriginal)).ofertas
            conexion.prepareStatement(
                """INSERT INTO oferta(mensaje_id, indice, producto, categoria, reconocido, precio, moneda, confianza_precio,
                   cantidad_base, unidad_base, precio_unitario, disponibilidad) VALUES (?,?,?,?,?,?,?,?,?,?,?,?)""").use { ps ->
                ofertas.forEachIndexed { i, o ->
                    ps.setLong(1, mensajeId); ps.setInt(2, i); ps.setString(3, o.producto); ps.setString(4, o.categoria)
                    ps.setInt(5, if (o.productoReconocido) 1 else 0)
                    ps.setObject(6, o.precio?.valor); ps.setString(7, o.moneda?.name); ps.setString(8, o.precio?.confianza?.name)
                    ps.setObject(9, o.cantidad?.valorBase); ps.setString(10, o.cantidad?.unidadBase?.abreviatura)
                    ps.setObject(11, o.precioUnitario); ps.setString(12, o.disponibilidad.name)
                    ps.addBatch()
                }
                ps.executeBatch()
            }
            ofertas.size
        }
    }

    /** Mensaje borrado en origen: desaparece con sus ofertas (cascada) y del índice FTS (trigger). */
    fun borrarMensaje(grupoId: Long, mensajeIdOrigen: Long): Boolean =
        conexion.prepareStatement("DELETE FROM mensaje WHERE grupo_id = ? AND mensaje_id_origen = ?").use { ps ->
            ps.setLong(1, grupoId); ps.setLong(2, mensajeIdOrigen); ps.executeUpdate() > 0
        }

    /** Al desactivar un grupo se borran todos sus datos, como exige el diseño de privacidad. */
    fun desactivarGrupo(grupoId: Long) = transaccion {
        conexion.prepareStatement("DELETE FROM mensaje WHERE grupo_id = ?").use { it.setLong(1, grupoId); it.executeUpdate() }
        conexion.prepareStatement("UPDATE grupo SET seleccionado = 0 WHERE id = ?").use { it.setLong(1, grupoId); it.executeUpdate() }
    }

    /** Equivalente a recibir `updateChatHasProtectedContent(true)`: se purga y se deja de guardar. */
    fun marcarProtegido(grupoId: Long) = transaccion {
        conexion.prepareStatement("DELETE FROM mensaje WHERE grupo_id = ?").use { it.setLong(1, grupoId); it.executeUpdate() }
        conexion.prepareStatement("UPDATE grupo SET protegido = 1 WHERE id = ?").use { it.setLong(1, grupoId); it.executeUpdate() }
    }

    /** Retención: borra mensajes con fecha anterior a `limite` (y los sin fecha si se indica). */
    fun aplicarRetencion(limite: LocalDate, incluirSinFecha: Boolean = false): Int =
        conexion.prepareStatement(
            "DELETE FROM mensaje WHERE fecha_dia < ?" + if (incluirSinFecha) " OR fecha_dia IS NULL" else "").use { ps ->
            ps.setLong(1, limite.toEpochDay()); ps.executeUpdate()
        }

    /**
     * Búsqueda: FTS sobre el texto normalizado + filtros estructurados en `oferta`.
     * `consultaFts` admite prefijos («arro*»). Nunca mezcla monedas al ordenar.
     */
    fun buscar(consultaFts: String, producto: String? = null, moneda: String? = null, precioMax: Double? = null,
               excluirNoDisponibles: Boolean = true): List<FilaOferta> {
        val sql = buildString {
            append("""SELECT o.id, g.nombre, m.mensaje_id_origen, m.fecha_dia, o.producto, o.precio, o.moneda,
                o.precio_unitario, o.unidad_base, o.disponibilidad
                FROM mensaje_fts f JOIN mensaje m ON m.id = f.docid JOIN grupo g ON g.id = m.grupo_id
                JOIN oferta o ON o.mensaje_id = m.id
                WHERE mensaje_fts MATCH ? AND g.seleccionado = 1 AND g.protegido = 0""")
            if (producto != null) append(" AND (o.producto = ? OR o.producto LIKE ?)")
            if (moneda != null) append(" AND o.moneda = ?")
            if (precioMax != null) append(" AND o.precio <= ?")
            if (excluirNoDisponibles) append(" AND o.disponibilidad <> 'NO_DISPONIBLE'")
            append(" ORDER BY o.moneda IS NULL, o.moneda <> 'CUP', o.moneda, o.precio IS NULL, o.precio")
        }
        return conexion.prepareStatement(sql).use { ps ->
            var i = 1
            ps.setString(i++, consultaFts)
            if (producto != null) { ps.setString(i++, producto); ps.setString(i++, "$producto %") }
            if (moneda != null) ps.setString(i++, moneda)
            if (precioMax != null) ps.setDouble(i++, precioMax)
            ps.executeQuery().use { rs ->
                buildList {
                    while (rs.next()) add(FilaOferta(
                        rs.getLong(1), rs.getString(2), rs.getLong(3),
                        rs.getObject(4)?.let { LocalDate.ofEpochDay((it as Number).toLong()) },
                        rs.getString(5), rs.getObject(6) as Double?, rs.getString(7), rs.getObject(8) as Double?,
                        rs.getString(9), rs.getString(10)))
                }
            }
        }
    }

    /** Columnas de una tabla (para comprobar que no se guardan datos personales). */
    fun columnas(tabla: String): List<String> {
        require(tabla in setOf("grupo", "mensaje", "oferta")) { "tabla no permitida" }
        return conexion.createStatement().use { st ->
            st.executeQuery("PRAGMA table_info($tabla)").use { rs -> buildList { while (rs.next()) add(rs.getString("name")) } }
        }
    }

    /** Texto guardado de un mensaje (pruebas de privacidad). */
    fun textoGuardado(grupoId: Long, mensajeIdOrigen: Long): String? =
        conexion.prepareStatement("SELECT texto_normalizado FROM mensaje WHERE grupo_id = ? AND mensaje_id_origen = ?").use { ps ->
            ps.setLong(1, grupoId); ps.setLong(2, mensajeIdOrigen); ps.executeQuery().use { if (it.next()) it.getString(1) else null }
        }

    fun contar(tabla: String): Int {
        require(tabla in setOf("grupo", "mensaje", "oferta", "mensaje_fts")) { "tabla no permitida" }
        return conexion.createStatement().use { st -> st.executeQuery("SELECT COUNT(*) FROM $tabla").use { it.next(); it.getInt(1) } }
    }

    /** Coincidencias en el índice FTS (para comprobar que los triggers lo mantienen al día). */
    fun contarFts(consulta: String): Int =
        conexion.prepareStatement("SELECT COUNT(*) FROM mensaje_fts WHERE mensaje_fts MATCH ?").use { ps ->
            ps.setString(1, consulta); ps.executeQuery().use { it.next(); it.getInt(1) }
        }

    private fun grupoAdmiteDatos(grupoId: Long): Boolean =
        conexion.prepareStatement("SELECT seleccionado = 1 AND protegido = 0 FROM grupo WHERE id = ?").use { ps ->
            ps.setLong(1, grupoId); ps.executeQuery().use { it.next() && it.getBoolean(1) }
        }

    private fun contarOfertas(mensajeId: Long): Int =
        conexion.prepareStatement("SELECT COUNT(*) FROM oferta WHERE mensaje_id = ?").use { ps ->
            ps.setLong(1, mensajeId); ps.executeQuery().use { it.next(); it.getInt(1) }
        }

    private fun <T> transaccion(bloque: () -> T): T {
        val previo = conexion.autoCommit
        conexion.autoCommit = false
        try {
            val r = bloque(); conexion.commit(); return r
        } catch (e: Throwable) {
            conexion.rollback(); throw e
        } finally {
            conexion.autoCommit = previo
        }
    }

    fun versionSqlite(): String = conexion.createStatement().use { st -> st.executeQuery("SELECT sqlite_version()").use { it.next(); it.getString(1) } }

    override fun close() = conexion.close()
}
