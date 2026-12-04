# Pendientes reportados (versión 0.10.0)

Lista de lo que se ve mal en la app. Se anota aquí y se arregla todo junto en la próxima versión.

| # | Qué se ve mal | Dónde | Estado |
|---|---|---|---|
| 1 | «Precio dudoso» falso en huevos: «huevo suelto 130 mn» es 1 huevo y se compara con el cartón de 30 (~3.800). Tratar «suelto», «unidad», «c/u» como 1 unidad (precio por unidad) y no marcarlo como dudoso. Revisar casos parecidos (salchicha suelta). | Buscar · etiqueta «Precio dudoso» | Hecho (0.11) |
| 2 | «mentol fuerte para los huesos vaporu 600» sale como Huevos: el corrector cambia «huesos» por «huevos». Es una pomada. Proteger «huesos» (y revisar palabras parecidas) y no asignar un alimento a líneas que parecen de farmacia (pomada, mentol, vaporú). | Lectura de anuncios (corrector) | Hecho (0.11) |
| 3 | Compilación de TDLib en GitHub Actions cortada en el último paso (enlazado de libtdjni, código 143, probable falta de memoria). Añadir swap al workflow y volver a lanzarlo. | .github/workflows/tdlib-android.yml | Hecho (0.11) |
| 4 | Al tocar «+» (añadir a la lista): animación corta, el «+» da una vuelta y se convierte en ✔. Tocar de nuevo lo quita de la lista (✔ → +). | Fila de oferta en Buscar | Hecho (0.11) |
| 5 | Filtros de Buscar: 1) precio mín/máx (ya existe en Filtros: hacerlo más visible), 2) solo hoy / últimos 7 días, 3) por grupo: ver uno (ya existe) o excluir uno, 4) ocultar precios dudosos. | Buscar · Filtros | Hecho (0.11) |
| 6 | «discos internos de laptop de 1 tera… 40 usd» sale como Laptop: el producto es el disco; «de/para laptop» solo lo describe. Cuando «de/para laptop» sigue a otro producto o palabra (discos, cargador, batería, funda), el producto es el primero. | Lectura de anuncios | Hecho (0.11) |
| 7 | Ficha de laptop Dell con «Hace domicilio» sin que el anuncio lo diga: revisar de dónde sale (puede venir de otra línea o del pie). Además, en fichas técnicas: «i5-1335u» se lee como cantidad «1335 u» (0,01 CUP/u) y «14» de la pantalla como precio de 14 CUP. No tomar modelos de procesador ni tamaños de pantalla como cantidad o precio. | Detalles · lectura de precios | Hecho (0.11) |
| 8 | La línea final «movil» (donde estaba el número del vendedor, que la app quita) se toma como oferta de «Teléfono» sin precio. «movil», «tel», «whatsapp» como contacto, o una palabra suelta sin precio ni cantidad al final del anuncio, no deben crear oferta. | Lectura de anuncios | Hecho (0.11) |
| 9 | Barra de navegación flotante tipo píldora, solo iconos. | Navegación | Hecho (0.11) |

## Para la 0.12

| # | Qué se ve mal | Dónde | Estado |
|---|---|---|---|
| 10 | Ficha técnica de laptop Dell sin precio muestra «11 CUP (supuesto)» (toma «Windows 11»). En fichas técnicas, versiones (Windows 11, Android 13, Bluetooth 5.3), modelos, tamaños y puertos nunca son precio. Si no hay un precio claro (moneda, «$», «en N», «a N»), mostrar «Precio no indicado». Revisar de forma amplia los números sueltos usados como precio. | Lectura de precios | Hecho (0.12) |

## Para la 0.15 (lote de arreglos, decisión del proyecto, 3 dic 2026)

| # | Qué pide | Dónde | Estado |
|---|---|---|---|
| 11 | Ajustes desordenado: agrupar en 8 secciones con título (decisión del proyecto). | Ajustes | Hecho (0.15) |
| 12 | Gráfica de Tendencias plana: escala ajustada al rango real (mínimo 1,5 % del valor), curva suave, área con degradado, guías, mín./máx., animación y las dos caras de la divisa juntas. | Tendencias | Hecho (0.15) |
| 13 | Primera lectura lenta (1 grupo, 7 min, 16 %): repetidos y precios dudosos se recalculaban en cada lote sobre toda la base; ahora una vez al final, y se descarga mientras se guarda. Mismo ritmo de peticiones a Telegram. | Telegram | Hecho (0.15) |
| 14 | «Sugerida: Colón» no quitaba el aviso: la escritura esperaba a que terminara el lote en curso. Ahora el aviso se quita al momento y los lotes son cortos. | Buscar | Hecho (0.15) |
| 15 | Fallo encontrado al probar: dos lotes del mismo grupo en el mismo segundo chocaban (huella de importación repetida) y cortaban la lectura. | Telegram | Hecho (0.15) |

## Para la 0.17 (decisión del proyecto, 3 dic 2026)

| # | Qué | Estado |
|---|---|---|
| 16 | Lista de la compra inteligente: total y en qué grupo sale más barata cada cosa. | Hecho (0.17) |
| 17 | Búsqueda tolerante a faltas de ortografía y sinónimos. | Hecho (0.17) |
| 18 | Compartir oferta con enlace al mensaje original, sin teléfonos. | Hecho (0.17) |
| 19 | Guía corta la primera vez que se abre la app. | Hecho (0.17) |
| 20 | Aviso cuando baja el precio de un favorito. | Hecho (0.17) |

## Después de la beta (decisión del proyecto, 3 dic 2026)

| # | Qué | Estado |
|---|---|---|
| 21 | Mascota original de ARVIKO inspirada en el logo (estrella y «A»), dibujada en Compose, solo en pantallas vacías, carga y guía; sin parecerse a mascotas de otras marcas. Proponer 3 diseños cuando el proyecto lo decida. | Idea |
