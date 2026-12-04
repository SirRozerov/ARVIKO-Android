# Telegram y TDLib: lista técnica de comprobación

> **No se ha iniciado ninguna sesión de Telegram, no se ha registrado `api_id`/`api_hash`
> y no se ha integrado TDLib.** Referencia: estudio de viabilidad v4
> (https://claude.ai/artifact/MqXoKocJPJoiNiUvYxH33K). Las citas oficiales de abajo
> proceden de ese estudio; esta noche no las he vuelto a verificar una por una. Nada de
> esto es una autorización oficial: las interpretaciones se marcan como tales.

## Bloqueos vigentes (del estudio v4, sin cambios)

1. Cláusula 1.3 de los API ToS: desfavorable, leída literalmente, para un cliente solo de lectura.
2. No confirmado que la agregación local de ofertas sea «uso ordinario y legítimo».
3. Sin aclaración oficial de qué significa «saved locally» para contenido protegido.
4. `use_message_database=false` propuesto, pero su comportamiento real está sin comprobar.
5. Riesgo de exposición del `api_hash` en un APK público sin resolver.
6. → La integración TDLib no empieza hasta resolver lo anterior.
7. → Sí se avanza con el motor sin Telegram (hecho esta noche).

## Lista de comprobaciones para la prueba técnica (etapa 1 del plan v4)

Cada punto debe quedar con evidencia (registro, captura o prueba automatizada). Usar el
entorno de pruebas de Telegram (`use_test_dc = true`) y nunca una cuenta personal real
hasta el final.

### A. Compilación e integración
- [ ] TDLib compilada desde un commit fijado (Docker reproducible), interfaz Java.
- [ ] ABIs generadas (arm64-v8a, armeabi-v7a, x86_64) y tamaño por ABI.
- [ ] Alineación de 16 KB de las `.so` (requisito de Google Play) — comprobar con `zipalign -c -P 16`.
- [ ] Versión de OpenSSL usada (la 1.1.1 por defecto ya no tiene soporte público).
- [ ] `minSdk` real que soporta la biblioteca.
- [ ] Memoria nativa en reposo y sincronizando; impacto en batería en 1 h.

### B. Parámetros de TDLib
- [ ] `setTdlibParameters` con `use_message_database = false`, `use_chat_info_database` (decidir),
      `use_file_database = false`, `database_encryption_key` derivada del Keystore.
- [ ] Verificar que tras reiniciar la app **no** queda caché de mensajes en el directorio de TDLib
      (inspeccionar el tamaño y contenido del directorio de base de datos antes/después).
- [ ] Medir el consumo de red extra al no tener caché (arranque en frío con 5, 10, 20 grupos).
- [ ] `setAutoDownloadSettings` sin descargas automáticas; no llamar a `downloadFile`.
- [ ] `setNetworkType` en cada cambio de red; proxy configurable.

### C. Autenticación
- [ ] Máquina de estados completa: `authorizationStateWaitTdlibParameters` → teléfono → código → 2FA → lista; y QR.
- [ ] Errores: código incorrecto, `FLOOD_WAIT_X` (respetar el tiempo), número bloqueado.
- [ ] ARVIKO nunca guarda el teléfono, el código ni la contraseña 2FA.
- [ ] `logOut` borra los datos de TDLib; después borrar Room y la clave del Keystore. Sin red: `destroy` + aviso.

### D. Selección de grupos (solo grupos en la v1)
- [ ] `loadChats` y actualizaciones de la lista; solo `chatTypeBasicGroup` y `chatTypeSupergroup`.
- [ ] Excluir si `supergroup.is_channel` (canal).
- [ ] Excluir si `supergroup.has_linked_chat` (grupo de discusión de un canal) — filtro principal.
- [ ] Comprobación secundaria `supergroupFullInfo.linked_chat_id` (0 = ninguno **o desconocido**).
- [ ] Excluir si `supergroup.is_broadcast_group`.
- [ ] Excluir si `chat.has_protected_content`; escuchar `updateChatHasProtectedContent` y purgar.
- [ ] Por defecto ningún grupo seleccionado; al desactivar uno se borran sus datos.
- [ ] Mostrar en la UI el motivo de cada exclusión.

### E. Mensajes
- [ ] Antes de guardar: grupo seleccionado, no protegido, `message.can_be_saved = true`,
      `message.is_channel_post = false`; decidir sobre `forward_info.origin = messageOriginChannel` (prudente: descartar).
- [ ] Mensajes autodestructivos: respetar su desaparición (borrar de Room al expirar).
- [ ] Histórico con `getChatHistory` (máx. 100 por llamada), profundidad limitada (p. ej. 30 días) y pausas.
- [ ] En directo con `updateNewMessage`; respuestas procesadas en orden.
- [ ] `viewMessages` solo para lo que el usuario ve en el visor (no marcar leído en segundo plano).

### F. Ediciones y borrados
- [ ] `updateMessageEdited` + `updateMessageContent` → re-extraer (ya probado en el almacén JVM).
- [ ] `updateDeleteMessages`: borrar salvo `from_cache = true` (probado en JVM el borrado en cascada).
- [ ] Medir qué borrados llegan con la app cerrada (supergrupos) y documentar el hueco.
- [ ] Revalidar mensajes recientes al abrir un grupo.

### G. Límites de solicitudes
- [ ] Tratar `FLOOD_WAIT_X` / error 429 esperando X segundos; nunca reintentos en bucle.
- [ ] Sin acciones automáticas (ni envíos, ni uniones a grupos, ni reacciones).
- [ ] WorkManager con intervalos amplios (≥ 15 min) y solo con red adecuada.

### H. Cumplimiento visible
- [ ] Aviso «usa la API de Telegram» en bienvenida y ficha; no usar «Telegram» en el nombre ni su logo.
- [ ] Visor fiel por grupo (orden, fecha, ediciones y borrados reflejados).
- [ ] Ningún contenido sale del teléfono; ningún modelo de IA/ML sobre mensajes.

### I. api_id / api_hash
- [ ] Decidir titular (número dedicado al proyecto) y quién atiende avisos en < 10 días.
- [ ] No incluir los valores en el repositorio; inyectarlos al compilar (`local.properties` / secreto de CI).
- [ ] Documentar que cada fork use su propio `api_id`.
- [ ] Vigilar errores `API_ID_PUBLISHED_FLOOD` y similares.

## Preguntas abiertas para Telegram / asesoría legal

Ver la sección «Bloqueos antes de implementar» del estudio v4 (6 preguntas a Telegram y
8 para asesoría legal). Siguen sin respuesta.

## Cómo encaja con lo construido

- El filtro de cumplimiento será una función pura (probable en JVM): entrada = campos de
  TDLib copiados a un `data class`, salida = admitir/descartar + motivo.
- `AlmacenSqlite.marcarProtegido`, `desactivarGrupo`, `borrarMensaje` y la re-extracción en
  ediciones ya implementan y prueban en JVM las reacciones a esos eventos.
