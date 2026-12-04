# Base de datos (Room) e importación de exportaciones

Estado a 2 de diciembre de 2026: **funciona en el ordenador (JVM), sin el Android SDK.**
Sin commit todavía.

## Qué hay

- **`:datos`** (Room 2.8.5 + `BundledSQLiteDriver`, módulo Kotlin Multiplatform con destino JVM). 7 tablas:
  - `grupo`, `importacion`, `mensaje`, `mensaje_fts` (FTS4), `producto`, `oferta` y `posible_duplicado`.
  - El esquema está en `datos/schemas/arviko.datos.ArvikoDatabase/1.json`.
- **`ServicioImportacion`**: importa un `result.json` en dos pasadas (primero valida, después guarda todo en una sola transacción).
- **`RepositorioOfertas`**: buscar, comparar e historial de precios.
- **`:cli`**: la orden `arviko`. Se usa con `scripts/arviko`.

## Reglas aplicadas (aprobadas el 2 dic 2026)

- Solo se aceptan grupos (`private_group`, `private_supergroup`, `public_supergroup`). Se rechazan las exportaciones sin `type`.
- **Todos los reenvíos se descartan**.
- **El mismo archivo nunca se importa dos veces** (huella SHA-256), aunque esté renombrado.
- **Cada mensaje existe una vez por grupo**: si cambia, es una edición y se vuelve a extraer.
- **Lo que desaparece dentro del rango de fechas que cubre la nueva exportación se borra.**
- **El texto se guarda 30 días.** Después se vacía y solo quedan las ofertas (producto, precio, cantidad, grupo y fecha) como historial de precios. Nunca se guardan el remitente, los contactos, el texto original ni la ruta del archivo.
- **Los precios se guardan en céntimos enteros.**
- **El producto se guarda separado en base y variante**: buscar «arroz» encuentra también «arroz importado», pero `comparar` no los mezcla.

## Diferencias con el diseño

- **`@ConstructedBy`:** con un solo destino JVM, KSP no admite el `expect object` de Room, así que Room localiza la implementación por reflexión. Al añadir Android habrá que volver a `@ConstructedBy`.
- **Fechas:** el día sale de `date` (lo que mostraba Telegram) y la hora exacta de `date_unixtime`. Si no coinciden, se avisa.

## Uso en Debian

```bash
~/Proyectos/ARVIKO-Android/scripts/arviko importar ~/Descargas/ChatExport_2026-12-02/result.json
~/Proyectos/ARVIKO-Android/scripts/arviko estadisticas
~/Proyectos/ARVIKO-Android/scripts/arviko buscar "arroz hasta 3000 cup"
~/Proyectos/ARVIKO-Android/scripts/arviko comparar arroz
~/Proyectos/ARVIKO-Android/scripts/arviko historial arroz
~/Proyectos/ARVIKO-Android/scripts/arviko grupos
~/Proyectos/ARVIKO-Android/scripts/arviko borrar-grupo 1
```

La base se guarda en `~/.local/share/arviko/arviko.db`, en una carpeta que solo puede leer
tu usuario. **No está cifrada.** La orden se niega a importar archivos que estén dentro de
un repositorio git, y `.gitignore` bloquea `result.json` y `ChatExport_*`.

## Pruebas (2 dic 2026)

`gradle test :datos:jvmTest --rerun-tasks --no-build-cache`: **192 pruebas, 0 fallos**
(173 del motor, 14 del prototipo SQLite y 19 de Room).

Rendimiento con 50 000 mensajes generados (8,4 MB de JSON):
- importar: unos 11 s;
- volver a importar el mismo archivo: 0,6 s;
- 20 búsquedas: 0,37 s;
- base resultante: 15 MB.

Registro: `docs/etapa-room/gradle-test.log`.

## Pendiente

- Probarlo con exportaciones reales.
- Cifrado (llegará con Android y SQLCipher).
- `androidTarget()` cuando se decida lo del SDK.
- Pantalla para marcar grupos protegidos o vinculados (hoy solo existe el campo `excluido_motivo`).
