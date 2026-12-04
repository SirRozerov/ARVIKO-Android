# Seguridad y privacidad

Separación clara entre lo que **ya está implementado y probado (JVM)** y lo que
**requiere Android SDK o TDLib**.

## Datos que maneja ARVIKO

| Dato | ¿Se guarda? | Dónde | Protección |
|---|---|---|---|
| Teléfono, código, contraseña 2FA de Telegram | **No** (los gestiona TDLib en memoria durante el inicio de sesión) | — | — |
| Sesión de Telegram (claves de autorización) | Sí, por TDLib | Directorio privado de la app | `database_encryption_key` derivada de una clave del Keystore |
| Lista de grupos y selección | Sí | Room | SQLCipher + exclusión de copias |
| Texto de mensajes | Sí, **normalizado y depurado** (sin menciones, enlaces de contacto, correos ni teléfonos) | Room | Ídem |
| Remitente / autor | **No** | — | — |
| Ofertas extraídas | Sí | Room | Ídem |
| Preferencias | Sí | DataStore | Exclusión de copias |

## Implementado ahora (JVM, con pruebas)

- `Privacidad.depurar`: quita `@menciones`, `t.me/…`, `wa.me/…`, correos y teléfonos antes de guardar (`PrivacidadTest`, `AlmacenSqliteTest`).
- El esquema no tiene columnas de remitente, usuario o teléfono (prueba automática).
- Borrado en cascada: mensaje → ofertas → índice FTS; desactivar grupo y grupo protegido purgan todo (probado).
- Retención por fecha (probado).
- Filtro de cumplimiento como función pura: canales, grupos vinculados, de difusión, protegidos, `can_be_saved`, reenvíos de canal, autodestructivos (`FiltroCumplimientoTest`).
- Consultas SQL siempre parametrizadas; texto con sintaxis SQL se guarda como dato (probado).

## Requiere Android SDK

- **Android Keystore**: clave AES-256 no exportable (`setUserAuthenticationRequired` opcional
  para bloquear con huella/PIN). De ella se derivan la contraseña de SQLCipher y la
  `database_encryption_key` de TDLib. Si el usuario borra datos o la clave se invalida, la
  base se considera perdida y se pide reconectar.
- **Cifrado de la base**: Room + SQLCipher (`SupportOpenHelperFactory`). Coste de rendimiento a medir en dispositivo.
- **Copias de seguridad**: `android:allowBackup="false"` y `dataExtractionRules` que excluyan
  bases, directorio de TDLib y preferencias (Android 12+). Así nada viaja a Google Drive ni a otro móvil.
- **Capturas de pantalla**: opción `FLAG_SECURE` en las pantallas del visor (configurable).
- **Sin permisos innecesarios**: solo `INTERNET` y `ACCESS_NETWORK_STATE`; nada de contactos, ubicación ni almacenamiento externo.
- **Sin SDK de analítica ni anuncios**. Registros de errores solo locales, sin contenido de mensajes.

## Requiere TDLib (bloqueado)

- `use_message_database=false`, `use_file_database=false`, sin descargas automáticas.
- Gestión de sesiones: mostrar sesiones activas (`getActiveSessions`) y permitir cerrar la de ARVIKO.
- **Desconexión**: `logOut` → borrar Room, directorio TDLib, preferencias y clave del Keystore;
  sin red → `destroy` y aviso de que la sesión sigue activa en el servidor hasta cerrarla desde otro dispositivo.
- Contenido protegido: no sincronizar; purgar al cambiar a protegido.

## Eliminación de información (pantalla «Gestión de datos»)

1. Borrar datos de un grupo. 2. Borrar todo lo anterior a N días. 3. Borrar todo y
cerrar sesión. Cada acción explica qué se borra y que no se puede deshacer.

## Datos personales de terceros

Los vendedores no han consentido que su mensaje se indexe en otro teléfono. Mitigaciones:
mínimo necesario (sin remitente ni contacto), retención corta, todo local y cifrado, y
el visor remite a Telegram para contactar. Sigue pendiente la consulta legal señalada en el estudio v4.

## Amenazas consideradas

| Amenaza | Mitigación |
|---|---|
| Robo del teléfono desbloqueado | Bloqueo opcional con biometría/PIN para abrir ARVIKO |
| Copia de seguridad en la nube | Exclusión explícita |
| Extracción del `api_hash` del APK | Sin solución técnica completa (estudio v4); vigilancia y número dedicado |
| Texto malicioso en mensajes | Se trata como dato; consultas parametrizadas; UI sin renderizar HTML |
| Enlaces en mensajes | No se abren automáticamente; se muestran como texto |
