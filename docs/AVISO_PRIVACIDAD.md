# Aviso de privacidad de ARVIKO Shop

ARVIKO es una app gratuita y de código abierto (GPL-3.0) que busca y compara ofertas publicadas en
grupos de Telegram. Todo funciona en tu teléfono.

ARVIKO Shop usa la API de Telegram y forma parte del ecosistema de Telegram, pero es una app independiente: no es de Telegram ni está afiliada ni respaldada por Telegram.

## Qué hace con tus datos

- **Tu cuenta de Telegram.** Entras con tu número y el código que te manda Telegram. Para conectarse
  a Telegram, ARVIKO usa por defecto su propia clave de app (api_id y api_hash de ARVIKO Shop), que va
  dentro de la app que se descarga de las versiones oficiales (si alguien compila ARVIKO desde el código,
  esa copia no la lleva y pide claves propias). Si lo prefieres, puedes poner tus propias claves en
  Ajustes → Telegram → Opciones avanzadas. La sesión y tus claves, si las pones, se guardan cifradas en
  tu teléfono. ARVIKO no las envía a nadie más que a Telegram.
- **Los grupos.** ARVIKO solo lee los grupos que eliges. No envía mensajes, no se une a grupos y no
  lee chats privados, canales ni grupos que protegen su contenido (los que no permiten copiar ni
  reenviar). Tampoco guarda mensajes que Telegram marca como no guardables, autodestructivos o reenviados.
  Cuando abres un anuncio en detalle, Telegram lo cuenta como visto, igual que si lo abrieras en Telegram;
  lo que ARVIKO lee en segundo plano no se marca.
- **Cuándo lee.** Al abrir la app, si pasaron más de 15 minutos desde la última lectura; al deslizar
  hacia abajo en Buscar o pulsar «Leer»; y, solo si enciendes «Revisar con la app cerrada» (apagado de
  fábrica), cada 3 horas como mucho, con internet y batería suficiente.
- **Lo que guarda.** De cada anuncio guarda el texto y las ofertas que encuentra (producto, precio,
  cantidad, fecha, grupo). Antes de guardar quita teléfonos, menciones, correos y enlaces. Nunca guarda
  quién publicó el anuncio en su base de datos. Lo más antiguo que el límite que eliges (60 días por defecto) se borra solo.
- **Lo que guarda la conexión con Telegram.** Para funcionar, la conexión con Telegram (la librería
  oficial TDLib) guarda cifrada en el teléfono tu sesión y la información básica de tus chats y de las
  personas que ve en ellos (por ejemplo, nombres y alias), como hace cualquier app de Telegram. No guarda
  los mensajes ni los archivos. ARVIKO no usa esa información y se borra al cerrar sesión o desinstalar.
- **Lo que recibe Telegram.** Como cualquier app de Telegram, al conectarse Telegram recibe el modelo
  del teléfono, la versión de Android, la versión de ARVIKO y tu dirección IP.
- **Tus búsquedas recientes.** Para ponerlas como botones, ARVIKO recuerda tus últimas 8 búsquedas,
  cifradas en el teléfono. Puedes borrarlas o apagarlo en Ajustes → Búsqueda y datos.
- **Widget y resumen semanal.** El widget de la tasa y el resumen de los domingos salen de lo guardado en
  el teléfono, sin internet. Si activas el PIN de ARVIKO, el widget no enseña cifras.
- **Imágenes para compartir.** Solo llevan el producto o la tasa, la cifra y la fecha: nunca el vendedor,
  el grupo ni teléfonos. Se crean al momento y solo las ve quien tú elijas.
- **Tus listas y alertas.** Favoritos, búsquedas guardadas, lista de la compra y alertas se quedan en
  tu teléfono. Las notificaciones las genera la propia app; no pasan por ningún servidor.

## Qué no hace

- No tiene servidor propio ni cuentas de usuario.
- No usa publicidad, analítica ni rastreadores.
- No usa inteligencia artificial sobre tus mensajes.
- No vende ni comparte datos con nadie.

## Conexiones a internet

- **Telegram**, para leer los grupos que elegiste.
- **GitHub**, para saber si hay una versión nueva: cuando pulsas «Buscar actualizaciones» y, si
  está encendido «Avisarme de versiones nuevas» (Ajustes → Acerca de), cada 6 horas como mucho y solo con internet. Es una
  consulta a la lista pública de versiones, sin datos tuyos: GitHub solo ve tu dirección IP, como
  cualquier página web. Puedes apagarlo en ese mismo interruptor. ARVIKO no descarga ni instala nada sola.
- **GitHub (incidencias y código)**, solo si pulsas «Reportar en GitHub» o el botón de GitHub: se abre en tu
  navegador; ARVIKO no envía nada.
- **Página web e Instagram/WhatsApp**, solo si pulsas sus botones en «Síguenos»: se abren en tu
  navegador o en su app (la web es https://arviko-app.github.io/); ARVIKO no envía nada.
- **Correo**, solo si pulsas «Escribir por correo»: se abre tu app de correo con un mensaje a
  arviko.app@gmail.com que ya lleva la versión de ARVIKO y de Android. Tú lo lees, lo cambias y decides
  si lo envías. ARVIKO no envía nada por su cuenta ni añade tus grupos, ofertas o datos.
- **my.telegram.org**, solo si eliges usar tus propias claves y abres el asistente. Para guiarte,
  ARVIKO mira en qué paso estás (por ejemplo, si la página pide el número o ya muestra las claves).
  No guarda ni envía nada de esa página, ni lo que escribes en ella: tú copias las claves y las pegas.
  Al terminar se borra la sesión de la página.

## Seguridad en el teléfono

Lo que guarda ARVIKO está cifrado, lo que protege sobre todo si alguien copia los archivos del
teléfono. Pero con el teléfono desbloqueado y ARVIKO abierta todo es visible, y un programa malicioso
o un teléfono modificado («root») podrían leerlo. Te recomendamos activar el bloqueo con PIN o huella
de ARVIKO (Ajustes).

## Copias de seguridad

«Guardar copia» crea un archivo con tus ofertas y listas (sin teléfonos) donde tú elijas. Guárdalo en
un sitio seguro. Android no hace copia automática de los datos de ARVIKO.

## Borrar tus datos

- Ajustes → «Borrar todo» elimina todo lo guardado.
- «Cerrar sesión de Telegram» cierra la sesión en este teléfono.
- Desinstalar la app borra todos sus datos.

## Contacto

Web del proyecto: https://arviko-app.github.io/. Escribe a **arviko.app@gmail.com** (Ajustes → Acerca de → «Escribir por correo») o abre una incidencia («issue») en el repositorio de ARVIKO en GitHub, mantenido por **SirRozerov**: https://github.com/SirRozerov/ARVIKO-Android/issues.

Última actualización: 8 de diciembre de 2026.
