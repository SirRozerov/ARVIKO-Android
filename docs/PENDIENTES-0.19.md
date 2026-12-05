# Pendientes tras probar la 0.18.0 (anotado el 5 dic 2026)

Solo anotado. No se toca código hasta que el proyecto lo ordene.

## 1. Nombre del producto demasiado general
- Un anuncio vende «paquete sellado de contramuslos de 4 lb» y la app lo llama «Muslo de pollo».
- En «pollo» casi todo sale como «Muslo de pollo», aunque sean paquetes de pollo (9-10 muslos), paquetes de 10 lb, javas, etc.
- Pasa igual con otros productos: hay que distinguir el corte o tipo (muslo / contramuslo / pechuga / picadillo) y la presentación (paquete, jaba, caja, unidad, por libra).
- Idea: un nombre más fiel al anuncio («Contramuslo de pollo · paquete 4 lb»), y no unificar cortes distintos.

## 2. Partes que se ven toscas
- Botón «Buscar actualizaciones» (Ajustes → Acerca de): botón azul plano, se ve cutre.
- Revisar con el mismo criterio el resto: botones de Acerca de, «Reportar un fallo», tarjetas de Ajustes.

## 3. Secciones desplegables de Ajustes
- Al abrir una sección, el contenido parece entrar «desde la izquierda» y se ve raro.
- Propuesta: que se despliegue solo hacia abajo (expandVertically desde arriba + fundido), la flecha gira, y la pantalla se desplaza para dejar la sección a la vista.

## 4. Búsqueda (lo más importante)
- «play» devuelve «Culeros», «Mando» sin precio y «Televisor»: resultados poco relevantes.
- Un anuncio con una lista de muchos artículos (nevera, espejo, lavadora, tv, bicicleta, play station 2…) se guarda como UNA oferta («Televisor de 32 pulgadas cover para los telefonos play station 2 piratiado»).
- Hacer:
  - partir los anuncios con un artículo por línea en ofertas separadas, aunque no tengan precio;
  - que la búsqueda cuente palabras completas y sinónimos (play = play station, ps2/ps4…), y que el nombre del producto pese más que el resto del texto;
  - ordenar por relevancia antes que por fecha cuando la coincidencia es débil;
  - una batería de unas 100 búsquedas reales con su resultado esperado, para medir y no empeorar.
- Datos reales: las ofertas del teléfono de Roz (copia de seguridad), siempre fuera del repositorio.

## Estado (5 dic 2026, madrugada; sin APK ni commit)
- Hecho 1: «contramuslo de pollo» es su propio producto; etiqueta de presentación por oferta (Paquete sellado, Paquete, Jaba, Caja, Bolsa, Pomo, Tubo, Por peso). VERSION_EXTRACCION = 11 (pedirá recalcular).
- Hecho 2: tarjeta de versión en Acerca de (ARVIKO, versión, botón ancho con icono, resultado en tarjeta) y botón de reportar más cuidado.
- Hecho 3: las secciones de Ajustes se despliegan hacia abajo con fundido y la flecha gira; sin animación si se reducen.
- Hecho 4 (primera vuelta): catálogos sin precios se parten por línea; palabras completas antes que prefijos («play» ya no trae «playa»/culeros); sinónimos (play/ps4, compu/laptop, cel/celular…); modelos con números («ps4»); dentro de cada día, primero donde la palabra está en el nombre; «arroz 1 lb 280, frijoles 1 lb 300» ya se parte. Batería de 23 búsquedas en datos/src/jvmTest/.../BateriaBusquedasTest.kt.
- Falta: probar con las ofertas reales del teléfono y ampliar la batería a ~100 búsquedas.

## Segunda vuelta con datos reales (5 dic 2026, mañana)
- Copia del teléfono abierta con scripts/abrir-copia.py (base en ~/Descargas/ARVIKO/datos/, fuera de Git). Informe de 56 búsquedas con datos/src/jvmTest/.../BusquedasRealesTest.kt (ARVIKO_REAL=1).
- Corregido: la palabra que va después del precio ya no cuenta (era del producto siguiente); el mismo anuncio en varios grupos sale una vez; búsquedas de palabras sueltas en paralelo y con caché (olla 5,6 s → 0,9 s en la laptop); «100ah», «1280wh», «16kw» no son precios; «colgador» ya no se corrige a «cargador», ni «cansado» a «candado», ni «motor» a «moto»; «motos de gasolina» es moto; «moto g» es un teléfono; «recarga móvil» es su propio producto; en catálogos sin precios el título no arrastra todos los artículos.
- Batería: 28 búsquedas + 4 pruebas de casos reales, todas aciertan.
- Pendiente: años leídos como precio («0 milla 2026»), «telefono» como nombre genérico de cientos de modelos (mostrar el modelo), y medir la velocidad en el teléfono.

## Tercera vuelta (5 dic 2026)
- Hecho: los años sueltos («moto g play 2023», «0 milla 2026») ya no son precio; los precios redondos (2000, 2020) sí.
- Hecho: el teléfono lleva su modelo («telefono samsung a15», «telefono iphone 13 pro max»). `VERSION_EXTRACCION` 12.
- Hecho: «iphone», «redmi», «motorola» solo traen esa marca; «samsung» sola busca por palabra (también televisores Samsung).
- Hecho: batería de búsquedas con 93 casos, todos bien.
- Pendiente: medir velocidad en el teléfono; «champ» se corrige a «champu»; teléfonos sin modelo en anuncios que solo nombran la marca.
- Hecho: las preguntas sin precio («precious de los frijoles negros», «a como…», «le queda…», «alguien que tenga…») ya no son ofertas. En los datos reales: 5.
- Hecho: la propaganda en inglés («tap here to binge…») ya no son ofertas. En los datos reales: 448 mensajes.
- Hecho (4.ª vuelta): «950 a partir de 5 a 850» toma 950; «pasta de dientes» es pasta dental; «crema d piel»; «champ» ya no es champú.
- Hecho (interfaz): nombres con concordancia y tildes («Frijoles negros», «Teléfono Samsung A15»); «Sin precio» en gris en el detalle.
- Play Protect y funciones nuevas: ver `docs/PROPUESTAS-0.19.md`.
