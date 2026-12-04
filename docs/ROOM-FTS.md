# Room y búsqueda FTS: diseño

Estado: **diseño + prototipo SQLite en JVM**. Room **no** se ha probado (no hay Android
SDK ni Room KMP instalados). El esquema equivalente sí se ha ejecutado en SQLite sobre
JVM con `sqlite-jdbc` (ver resultados en [PLAN-PRUEBAS.md](PLAN-PRUEBAS.md)).

## Lo que dice la documentación oficial (consultada el 2 dic 2026)

- Room permite entidades respaldadas por tablas virtuales FTS3, FTS4 o FTS5 con
  `@Fts3`, `@Fts4` o `@Fts5` ([Define data using Room entities](https://developer.android.com/training/data-storage/room/defining-data)).
- FTS5 depende del driver: en Android lo garantiza `BundledSQLiteDriver`; con el driver
  del sistema, en SDK antiguos el soporte es limitado ([@Fts5](https://developer.android.com/reference/kotlin/androidx/room3/Fts5)).
  `@Fts4` existe con opciones de tokenizador y `contentEntity` ([@Fts4](https://developer.android.com/reference/androidx/room/Fts4)).
- Con `contentEntity`, Room crea la tabla en modo *external content* y genera los
  triggers de sincronización.
- Room KMP soporta JVM de escritorio con `BundledSQLiteDriver` (`androidx.sqlite:sqlite-bundled`)
  ([Room para KMP](https://developer.android.com/kotlin/multiplatform/room)). Las páginas
  muestran versiones distintas (Room 2.8.4 y 3.0.2): hay que confirmar cuál es la estable
  antes de elegir. También aparecen páginas `androidx.room3`, cuyo estado no verifiqué.

## Modelo de datos

```mermaid
erDiagram
  GRUPO ||--o{ MENSAJE : contiene
  MENSAJE ||--o{ OFERTA : genera
  MENSAJE ||--|| MENSAJE_FTS : indexa
  GRUPO {
    long id PK
    long chat_id_origen UK "chat_id de TDLib; null si importado"
    string nombre
    bool seleccionado
    bool protegido
  }
  MENSAJE {
    long id PK
    long grupo_id FK "ON DELETE CASCADE"
    long mensaje_id_origen "UNIQUE con grupo_id"
    long fecha_dia
    string texto_normalizado "sin remitente"
    string huella "SHA-256, detecta ediciones"
    bool editado
  }
  OFERTA {
    long id PK
    long mensaje_id FK "ON DELETE CASCADE"
    int indice "UNIQUE con mensaje_id"
    string producto
    string categoria
    double precio
    string moneda
    double cantidad_base
    string unidad_base
    double precio_unitario
    string disponibilidad
    long cluster_id "duplicados"
  }
```

Decisiones de privacidad del modelo: **no** se guarda el remitente, su nombre, su
teléfono ni el texto original con formato; solo el texto normalizado que hace falta para
buscar. El enlace al mensaje original se reconstruye con `chat_id_origen` +
`mensaje_id_origen` para abrirlo en el visor.

### Entidades Room previstas (boceto; no compilado)

```kotlin
@Entity(tableName = "grupo", indices = [Index(value = ["chat_id_origen"], unique = true)])
data class GrupoEntity(@PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "chat_id_origen") val chatIdOrigen: Long?, val nombre: String,
    val seleccionado: Boolean, val protegido: Boolean)

@Entity(tableName = "mensaje",
    foreignKeys = [ForeignKey(GrupoEntity::class, ["id"], ["grupo_id"], onDelete = ForeignKey.CASCADE)],
    indices = [Index(value = ["grupo_id", "mensaje_id_origen"], unique = true), Index("fecha_dia")])
data class MensajeEntity(@PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "grupo_id") val grupoId: Long,
    @ColumnInfo(name = "mensaje_id_origen") val mensajeIdOrigen: Long,
    @ColumnInfo(name = "fecha_dia") val fechaDia: Long?,
    @ColumnInfo(name = "texto_normalizado") val textoNormalizado: String,
    val huella: String, val editado: Boolean = false)

@Fts4(contentEntity = MensajeEntity::class)
@Entity(tableName = "mensaje_fts")
data class MensajeFts(@ColumnInfo(name = "texto_normalizado") val textoNormalizado: String)

@Entity(tableName = "oferta",
    foreignKeys = [ForeignKey(MensajeEntity::class, ["id"], ["mensaje_id"], onDelete = ForeignKey.CASCADE)],
    indices = [Index(value = ["mensaje_id", "indice"], unique = true),
               Index(value = ["producto", "moneda", "precio_unitario"]), Index("categoria"), Index("cluster_id")])
data class OfertaEntity(/* columnas de la tabla oferta */)
```

## Consultas clave

```sql
-- Búsqueda: FTS para el texto + filtros estructurados. Nunca mezclar monedas al ordenar.
SELECT o.*, g.nombre, m.mensaje_id_origen, m.fecha_dia
FROM mensaje_fts f
JOIN mensaje m ON m.id = f.docid
JOIN grupo g ON g.id = m.grupo_id
JOIN oferta o ON o.mensaje_id = m.id
WHERE mensaje_fts MATCH :consulta          -- p. ej. 'arro*'
  AND g.seleccionado = 1 AND g.protegido = 0
  AND (o.producto = :producto OR o.producto LIKE :producto || ' %')
  AND o.moneda = :moneda AND o.precio <= :max
  AND o.disponibilidad <> 'NO_DISPONIBLE'
ORDER BY o.moneda IS NULL, o.moneda <> 'CUP', o.moneda, o.precio IS NULL, o.precio;

-- Comparación por precio unitario dentro de una moneda y magnitud
SELECT * FROM oferta WHERE producto = :p AND moneda = :m AND unidad_base = :u
  AND precio_unitario IS NOT NULL ORDER BY precio_unitario;
```

La tolerancia a errores ortográficos **no** la da FTS: la consulta se corrige primero
con el `Corrector` del motor (y se prueba también el prefijo `palabra*`).

## Operaciones

| Operación | Qué hace | Probado en JVM |
|---|---|---|
| Alta | `INSERT mensaje` + extracción + `INSERT oferta` en una transacción; FTS por trigger | Sí |
| Mismo texto otra vez | Huella igual → no se toca nada | Sí |
| Edición (`updateMessageContent`) | Nuevo texto, `editado = 1`, borrar ofertas y re-extraer; sin versiones anteriores | Sí |
| Borrado (`updateDeleteMessages`, salvo `from_cache = true`) | `DELETE mensaje` → cascada a ofertas, trigger limpia FTS | Sí |
| Desactivar grupo | Borrar todos sus mensajes; no admitir nuevos | Sí |
| Grupo pasa a protegido (`updateChatHasProtectedContent`) | Purgar y dejar de guardar | Sí |
| Retención | `DELETE mensaje WHERE fecha_dia < :limite` | Sí |
| Deduplicación | `Deduplicador` del motor sobre las ofertas recientes; escribe `cluster_id`; no borra | Motor sí; persistencia del `cluster_id` no |
| Cerrar sesión | Borrar el archivo de base y la clave del Keystore | No (Android) |

## Qué se puede probar en JVM y qué necesita Android

| Se puede en JVM (hecho o factible) | Necesita Android / SDK |
|---|---|
| Motor completo (hecho) | Room con el driver del sistema Android |
| Esquema SQL, triggers FTS4, cascadas, retención (hecho con sqlite-jdbc) | SQLCipher para Android y rendimiento con cifrado |
| FTS5 con `sqlite-jdbc` (factible) | Comportamiento de FTS en versiones antiguas del SQLite del sistema |
| Room KMP + `BundledSQLiteDriver` en JVM (factible; requiere descargar Room/KSP desde Google Maven — Apache-2.0 — y que lo revises) | Migraciones con `AutoMigration` en dispositivo, WorkManager, Keystore |
| Rendimiento orientativo (hecho: ver PLAN-PRUEBAS) | Rendimiento real en un teléfono de gama baja |

## Retención recomendada

30 días por defecto, configurable (7 / 30 / 90). Más corta reduce datos de terceros en
el teléfono y el riesgo de conservar mensajes borrados que no se notificaron.
