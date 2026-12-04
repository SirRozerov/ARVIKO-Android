# Motor de búsqueda (Kotlin/JVM)

Paquete `arviko.motor`, módulo `motor/`. Sin dependencias fuera de la biblioteca
estándar de Kotlin; se podrá usar tal cual desde la app Android.

## Componentes

| Paquete | Clase | Responsabilidad |
|---|---|---|
| `modelo` | `Modelos.kt` | `Oferta`, `Precio`, `Cantidad`, `Publicacion`, `Extraccion`, enums `Moneda`, `UnidadBase`, `Disponibilidad`, `Confianza` |
| `normalizacion` | `Texto` | Minúsculas, sin acentos (conserva ñ), sin emojis, conserva saltos de línea y decimales |
| | `Lexico` | 44 productos con formas, categoría y variantes. Dato, no lógica |
| | `Corrector` | Errores explícitos + Damerau-Levenshtein conservador |
| | `Canonizador` | Detecta productos (coincidencia más larga, variante, varios por texto) |
| `extraccion` | `Numeros` | 250 · 1.500 · 2,5 · 2k · 2k5 · 1.5 mil |
| | `Cantidades` | kg, lb, qq, g, l, ml, galón, u, docena, «cartón de 30» |
| | `Precios` | Elige el precio y la moneda; excluye teléfonos, fechas, horas, años, %, especificaciones |
| | `Disponibilidades` | DISPONIBLE / NO_DISPONIBLE / RESERVADO / NO_DECLARADA con negaciones |
| | `Fechas` | dd/mm, ISO, «5 de diciembre», «hoy/mañana», «hasta el 15» con ambigüedad declarada |
| | `ExtractorOfertas` | Publicación → una o varias ofertas (segmentación) |
| `reglas` | `ClasificadorRespuesta` | Respuestas de vendedores (confirmación, sin disponibilidad, modificada, ambigua) |
| | `Deduplicador` | Duplicados confirmados y posibles, sin borrar nada |
| | `Comparador` | Grupos por (moneda, magnitud) ordenados por precio unitario |
| `importacion` | `ImportadorTelegramDesktop`, `Json` | `result.json` de Telegram Desktop → `Publicacion` (solo id, fecha, texto; sin identidades; rechaza canales) |
| `cumplimiento` | `FiltroCumplimiento` | Reglas de la v1 (solo grupos) como función pura, lista para TDLib |
| `normalizacion` | `Privacidad` | Quita menciones, enlaces de contacto, correos y teléfonos antes de guardar |
| `busqueda` | `Consulta`, `InterpreteConsulta` | Texto libre → criterios + dudas; `refinar` entre turnos |
| | `MotorBusqueda` | Índice invertido en memoria, filtros, orden, relacionados, tolerancia a errores |

## Reglas de extracción de precio

1. Todo se calcula sobre el **mismo texto normalizado** (corrige el fallo de emojis).
2. Se reconocen primero las cantidades; sus números quedan ocupados.
3. Se excluyen: teléfonos cubanos (5XXXXXXX, 4+4, +53…), números de 8+ cifras, fechas,
   horas, años con contexto («modelo 2019», «del 2020»), porcentajes, especificaciones
   (GB, mAh, W, V, pulgadas…), «hasta el 15».
4. Cada número restante se puntúa: **3** si tiene moneda o `$` pegados (antes o
   después), **2** si lo introduce «a», «x», «en», «precio», «por», «vale», «sale»…,
   **1** si está suelto.
5. Con puntuación ≥ 2 gana el primero; si todos son sueltos, el mayor.
6. Moneda: la pegada al número (confianza ALTA); si no, la única mencionada en el
   segmento (MEDIA); `$` solo → ambigua; varias monedas → sin asignar.

## Ejemplos reales de entrada y salida

Salida obtenida con `./scripts/demo.sh` el 2 dic 2026:

```text
Entrada: 🔥🔥 Arroz 5 kg — 3000 cup, disponible
  → arroz | precio 3000.0 CUP [ALTA] | cantidad 5.000 kg | unitario 600.00/kg | DISPONIBLE
Entrada: Huevos cartón de 30
  → huevos | precio — | cantidad 30.000 u | unitario — | NO_DECLARADA   (aviso: sin precio declarado)
Entrada: Pollo 2000 cup
  → pollo | precio 2000.0 CUP [ALTA] | cantidad — | unitario — | NO_DECLARADA
Entrada: • Arroz 1 lb 120 cup ⏎ • Aceite 1 L 950 cup
  → arroz  | precio 120.0 CUP [ALTA] | cantidad 0.454 kg | unitario 264.55/kg
  → aceite | precio 950.0 CUP [ALTA] | cantidad 1.000 l  | unitario 950.00/l
Entrada: Vendo celular Samsung A15 128 GB en 180 USD, con cargador
  → telefono | precio 180.0 USD [ALTA]   (128 GB y A15 no son precio; «con cargador» es accesorio)
Entrada: Detergente en polvo 1 kg 900 cup. Disponible. No quedan de 500 g.
  → detergente | 900.0 CUP | 1 kg | DISPONIBLE (aviso: agotada al menos una presentación)
Entrada: Aceite 1 L $950 no disponible
  → aceite | precio 950.0 (moneda ?) [BAJA] | NO_DISPONIBLE (aviso: moneda ambigua)
```

## Casos ambiguos documentados (con prueba)

| Caso | Comportamiento | Prueba |
|---|---|---|
| `12/25` | Se interpreta mm/dd y se marca `ambigua` | `MultiproductoYFechasTest` |
| `31/02` | `fecha = null`, «fecha imposible» | ídem |
| `5/1` publicado en diciembre | 5 de enero del año siguiente | ídem |
| `hasta el 15` | Día 15 del mes de la publicación, `ambigua` | ídem |
| `pollo entre 2k y 3k` (sin moneda) | No filtra; duda `moneda_no_indicada` | `BusquedaTest` |
| `si, pero no hay de 5 kg` | `AMBIGUA` | `ReglasTest` |
| Mismo producto/precio/cantidad en dos grupos con texto distinto | Posible duplicado, no confirmado | `ReglasTest` |
| `Hay pollo y arroz, pregunten` | Una oferta (pollo); no se inventan dos | `MultiproductoYFechasTest` |
| `Cebollino un mazo 100 cup` | Sin cantidad (no se asume 30) | `ExtraccionTest` |

## Limitaciones conocidas

(Revisadas en una auditoría de calidad interna, 2 dic 2026.)

- Léxico pequeño (44 productos). Lo no reconocido conserva un nombre provisional y se avisa.
- El corrector no corrige palabras de ≤ 4 letras ni cambia la primera letra.
- La partición de una línea con varios productos solo ocurre si **cada** parte tiene precio.
- «2,000» se lee como 2000 en precios. En cantidades de kg/l/lb, «1,500» se lee como 1,5 y se avisa.
- «x 30» no se toma como cantidad; la variante detrás de la cantidad («leche 1 kg en polvo») no se reconoce.
- Umbrales del deduplicador heredados de Python; el parecido usa Levenshtein y debe
  recalibrarse con datos reales autorizados.
- La búsqueda en memoria es la referencia funcional; en Android la hará Room + FTS.
