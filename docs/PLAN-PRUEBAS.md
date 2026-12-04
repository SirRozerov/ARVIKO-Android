# Plan de pruebas y resultados

> **Actualización (auditoría de calidad, 2 dic 2026):** 152/152 con Gradle y 138/138 sin Gradle, tras añadir `RegresionesPythonTest` (8) y `CasosLimiteTest` (26) y corregir 18 defectos. Lo de abajo es el estado anterior a esa auditoría.

## Resultados reales (2 dic 2026)

Comando: `~/.local/opt/gradle-9.9.3/bin/gradle test` (JDK Temurin 17.0.21.1) →
**BUILD SUCCESSFUL, 117 pruebas, 0 fallos, 0 errores, 0 omitidas.** También se ejecutó
`./scripts/probar-sin-gradle.sh` (kotlinc + JUnit Console 6.1.3): **103 pruebas del
motor, 103 correctas**.

| Clase | Módulo | Pruebas | Resultado |
|---|---|---:|---|
| `ExtraccionTest` | motor | 22 | ✔ |
| `BusquedaTest` | motor | 23 | ✔ |
| `MultiproductoYFechasTest` | motor | 13 | ✔ |
| `ReglasTest` (respuestas, duplicados, comparación) | motor | 13 | ✔ |
| `NormalizacionTest` | motor | 12 | ✔ |
| `ImportadorTest` (JSON de Telegram Desktop) | motor | 8 | ✔ |
| `FiltroCumplimientoTest` | motor | 5 | ✔ |
| `RobustezYRendimientoTest` | motor | 4 | ✔ |
| `PrivacidadTest` | motor | 3 | ✔ |
| `AlmacenSqliteTest` (SQLite 3.54.1 + FTS4) | almacenamiento-jvm | 14 | ✔ |
| **Total** | | **117** | **✔** |

Rendimiento medido en el ordenador (i5-1235U, con el escritorio abierto; orientativo):

- Motor en memoria: indexar 5 000 publicaciones ≈ 0,74–0,89 s; 50 búsquedas ≈ 0,33–0,48 s.
- SQLite + FTS4 en JVM: insertar 5 000 mensajes (extracción incluida, una transacción por mensaje) ≈ 2,5–2,8 s; 20 búsquedas FTS con filtros ≈ 0,24 s.

### Errores encontrados y corregidos durante la sesión

Primera ejecución: 85 pruebas, 75 correctas. Fallos reales del código nuevo que se corrigieron:

1. «ya no hay» se clasificaba como ambigua: la alternativa «ya no» se comía la frase y «hay» quedaba como afirmación. → Negaciones más largas primero y negación cercana evaluada sobre el texto completo.
2. Una respuesta solo con emoji (👍) se trataba como vacía. → Vacía solo si el texto original está vacío; solo símbolos = ambigua.
3. «Vendo celular Samsung … con cargador» se partía en 3 ofertas. → Fusionar detecciones contiguas del mismo producto, tratar «con X» como accesorio y partir una línea solo si cada parte tiene su propio precio.
4. «arroz hasta el 5/12» reconocía el producto «pasta»: el corrector cambiaba «hasta» por «pasta». → El corrector exige la misma primera letra y protege palabras funcionales.
5. Dos expectativas de prueba estaban mal (no el código): «Piña» conserva la ñ; y dos pollos iguales en grupos distintos con texto distinto son *posible* duplicado, igual que en Python, no confirmado. Se corrigieron las pruebas y se añadieron casos que sí deben confirmarse.
6. En `ImportadorTest` usé un `date_unixtime` copiado de las exportaciones ficticias de Python esperando el 20/11, pero ese valor corresponde al 18/11 (las exportaciones ficticias tienen `date` y `date_unixtime` incoherentes). El código era correcto; se corrigió la prueba.
7. El script sin Gradle no incluía los recursos de prueba en el classpath; corregido.
8. Advertencias del compilador (`!!` innecesarios) eliminadas.

## Cobertura por área

| Área | Qué se prueba | Dónde | Estado |
|---|---|---|---|
| Parser | Corpus ficticio de 19 publicaciones: una oferta por publicación | `ExtraccionTest` | ✔ |
| Normalización | Acentos, ñ, emojis, viñetas, decimales, vacíos | `NormalizacionTest` | ✔ |
| Precios | k/mil, miles con punto, `$` ambiguo, moneda delante/detrás, sin moneda, regresiones 1–3 de la auditoría, teléfonos, fechas, horas, %, especificaciones | `ExtraccionTest` | ✔ |
| Cantidades y unidades | lb→kg, qq, g, l, cartón, «un mazo» sin cantidad | `ExtraccionTest` | ✔ |
| Disponibilidad | negativos, «no disponible», reservado, agotamiento parcial | `ExtraccionTest` | ✔ |
| Fechas | dd/mm, mm/dd ambiguo, imposibles, cambio de año, relativas, solo día | `MultiproductoYFechasTest` | ✔ |
| Varios productos | viñetas, línea sin producto, misma línea, sin precios separados | `MultiproductoYFechasTest` | ✔ |
| Duplicados | posible vs confirmado, texto igual con precio distinto, topes declarados | `ReglasTest` | ✔ |
| Comparación | nunca mezcla monedas ni magnitudes; no comparables aparte | `ReglasTest` | ✔ |
| Búsqueda | producto, relacionados, categoría, precio con moneda, orden, límite, tolerancia, retirar mensaje, `refinar` conserva `hasta` | `BusquedaTest` | ✔ |
| Casos ambiguos | rango sin moneda, rango invertido, monedas distintas | `BusquedaTest` | ✔ |
| Errores / robustez | 15 entradas extrañas (vacías, 10 000 caracteres, inyección SQL/HTML, bytes de control) | `RobustezYRendimientoTest` | ✔ |
| Rendimiento | 5 000 publicaciones en memoria y en SQLite | ambos | ✔ (umbrales holgados) |
| Persistencia | alta, edición, borrado, cascadas, FTS, retención, grupo desactivado/protegido | `AlmacenSqliteTest` | ✔ (SQLite JVM, **no Room**) |
| Privacidad | sin columnas personales, texto depurado, extracción intacta | `PrivacidadTest`, `AlmacenSqliteTest` | ✔ |
| Cumplimiento | filtro de chats y mensajes de la v1 | `FiltroCumplimientoTest` | ✔ (lógica; sin TDLib) |
| Importación | exportaciones ficticias, tramos, menciones, canales rechazados, fechas, huella, JSON roto | `ImportadorTest` | ✔ |
| Sincronización futura | — | — | Pendiente (requiere TDLib) |

## Pendiente (no ejecutable hoy)

- **Room** (entidades, DAO, migraciones): requiere Android o Room KMP (ver ROOM-FTS.md).
- **SQLCipher** y Keystore: requieren Android.
- **Sincronización** con TDLib: bloqueada. Plan: pruebas del `TelegramGateway` con un
  doble de prueba que emita secuencias de actualizaciones grabadas (nuevo, editado,
  borrado `from_cache`, cambio a protegido, `FLOOD_WAIT`).
- **UI**: pruebas de Compose (`createComposeRule`) y de accesibilidad.
- **Datos reales**: recalibrar umbrales con exportaciones autorizadas.
