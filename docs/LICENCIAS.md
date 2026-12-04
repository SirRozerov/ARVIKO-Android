# Licencias

## Dependencias actuales (comprobadas el 2 dic 2026)

| Componente | Versión | Uso | Licencia | Cómo se comprobó |
|---|---|---|---|---|
| Kotlin stdlib / compilador | 2.4.21 | Compilación y ejecución | Apache-2.0 | `kotlinc/license/LICENSE.txt` |
| kotlin-test, kotlin-test-junit5 | 2.4.21 | Solo pruebas | Apache-2.0 | Distribución de Kotlin |
| Gradle | 9.9.3 | Herramienta de compilación (no se distribuye) | Apache-2.0 | `LICENSE` de la distribución |
| JUnit (Jupiter, Platform) | 6.1.3 | Solo pruebas | EPL-2.0 | Proyecto JUnit |
| opentest4j, apiguardian | (transitivas de JUnit) | Solo pruebas | Apache-2.0 | Metadatos Maven |
| sqlite-jdbc (xerial) | 3.54.1.0 | Solo prototipo JVM | Apache-2.0 + BSD (código original de Zentus) | `META-INF/maven/.../LICENSE*` dentro del JAR |
| SQLite (dentro de sqlite-jdbc) | 3.54.1 | Solo prototipo JVM | Dominio público | sqlite.org |
| Eclipse Temurin JDK | 17.0.21.1 | Herramienta (no se distribuye) | GPLv2 + Classpath Exception | Ya instalado |

El módulo `motor`, que es lo que irá dentro de la app, solo depende de la biblioteca
estándar de Kotlin (Apache-2.0).

## Dependencias previstas para la app (no instaladas)

| Componente | Licencia | Nota |
|---|---|---|
| AndroidX (Room, Compose, Lifecycle, WorkManager, sqlite-bundled) | Apache-2.0 | Se descargan de Google Maven; son bibliotecas, distintas del acuerdo del SDK |
| Android SDK, NDK, Build Tools | Android SDK License Agreement (Google) | Cada desarrollador acepta su licencia al instalarlo; no es licencia libre |
| TDLib | Boost Software License 1.0 | Compatible con cualquier licencia de ARVIKO |
| OpenSSL (lo enlaza TDLib) | 1.1.1: OpenSSL/SSLeay · 3.x: Apache-2.0 | La 1.1.1 tiene problemas de compatibilidad con GPL |
| SQLCipher Community Edition | Licencia tipo BSD (Zetetic) | Para cifrar Room |

## Licencia de ARVIKO: GPL-3.0 (elegida el 3 dic 2026)

Texto oficial en `LICENSE` (descargado de gnu.org; SHA-256
`3972dc9744f6499f0f9b2dbf76696f2ae7ad8af9b23dde66d6af86c9dfb36986`, igual al que publica GitHub).

### Compatibilidad de lo que va dentro de la app

| Componente | Licencia | ¿Compatible con GPL-3.0? |
|---|---|---|
| Kotlin stdlib, kotlinx | Apache-2.0 | Sí (Apache-2.0 → GPL-3.0) |
| AndroidX: Compose, Room, Activity, Lifecycle, Core, sqlite-bundled | Apache-2.0 | Sí |
| SQLite (dentro de sqlite-bundled) | Dominio público | Sí |
| Fuente Inter (`app/src/main/res/font/inter.ttf`, de google/fonts) | SIL Open Font License 1.1 (`docs/licencias/Inter-OFL.txt`) | Sí: la OFL permite incluirla en software GPL |
| desugar_jdk_libs | GPL-2.0 con Classpath Exception | Sí: la excepción permite enlazarla |
| TDLib (integrado desde la 0.12; va dentro del APK) | Boost Software License 1.0 (no es GPL; se respetan sus avisos en `THIRD-PARTY-NOTICES.md`) | Sí |
| OpenSSL 3.x (lo usará TDLib) | Apache-2.0 | Sí. **No usar OpenSSL 1.1.1** (licencia OpenSSL/SSLeay, incompatible con GPL) |
| SQLCipher Community (`net.zetetic:sqlcipher-android` 4.21.0, desde la 0.14; SHA-1 comprobado con Maven Central) | Tipo BSD (aviso de copyright de Zetetic en los créditos) | Sí. Su cifrado usa LibTomCrypt (dominio público), no OpenSSL: comprobado en `libsqlcipher.so` |
| AndroidX Biometric 1.4.0, WorkManager 2.12.0 | Apache-2.0 | Sí |
| JUnit 6, kotlin-test (solo pruebas, no se distribuyen) | EPL-2.0 / Apache-2.0 | No afectan: no van en el APK |

Notas:
- El Android SDK y el NDK son herramientas con su propio acuerdo de Google; no se
  distribuyen dentro de ARVIKO.
- La licencia no cubre el nombre «ARVIKO» ni el logo: si se quiere protegerlos hace falta una
  política de marca aparte (pendiente).
- `api_id`/`api_hash` nunca van al repositorio (están en `local.properties`, ignorado por Git).

### Alternativas que se valoraron



Resumen que se usó para decidir:

| Licencia | Qué permite a otros | Consecuencias para ARVIKO |
|---|---|---|
| **Apache-2.0** | Usar, modificar y redistribuir, incluso en apps cerradas, con aviso de cambios | Máxima adopción y concesión explícita de patentes. Alguien podría publicar una versión cerrada con anuncios |
| **MIT** | Casi todo, solo pide conservar el aviso | Igual que Apache pero sin cláusula de patentes |
| **GPLv3** | Modificar y redistribuir solo si el derivado sigue siendo GPLv3 y con código fuente | Impide forks cerrados (y con anuncios cerrados). Compatible con dependencias Apache-2.0, BSL y BSD. Con OpenSSL 1.1.1 hay una incompatibilidad conocida: conviene OpenSSL 3.x o una excepción explícita |
| **AGPLv3** | Como GPLv3, y además obliga si se ofrece por red | Sin servidor, aporta poco frente a GPLv3 |
| **MPL-2.0** | Copyleft por archivo: los archivos modificados siguen abiertos; se puede combinar con código cerrado | Término medio |

Factores que afectan:

- **F-Droid** acepta cualquiera de ellas (todas son libres), pero exige que las dependencias también lo sean.
- **Google Play** acepta todas.
- **`api_hash`**: ninguna licencia lo protege; debe quedar fuera del repositorio en todo caso.
- **Marca**: la licencia de código no cubre el nombre ni el logo. Si se quiere proteger «ARVIKO» y su logo, conviene una política de marca aparte (como hace Mozilla).
- Cambiar de licencia más tarde exige el permiso de todos los que hayan contribuido código.

Si el objetivo prioritario es «gratuita, abierta y sin publicidad», **GPLv3** es la que
mejor lo garantiza en las copias de terceros. Si el objetivo es que el motor se reutilice
lo más posible, **Apache-2.0**. Es una decisión tuya.
