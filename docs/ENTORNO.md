# Entorno de desarrollo

Equipo: Debian 13, 8 GB de RAM y conexión lenta (~4 Mbps). Todo se instaló **en espacio de usuario**, sin `sudo`,
sin tocar los repositorios de Debian y sin desinstalar nada.

## Herramientas

| Herramienta | Versión | Ubicación | Licencia | Cómo llegó |
|---|---|---|---|---|
| JDK Eclipse Temurin | 17.0.21.1+2 | `~/.local/opt/jdk-17.0.21.1+2` | GPLv2 + Classpath Exception | **Ya estaba instalado**; se reutiliza |
| OpenJDK JRE (Debian) | 21.0.13.1 | `/usr/bin/java` | GPLv2 + CE | Ya estaba (solo JRE, sin `javac`); no se usa para compilar |
| Kotlin compiler | 2.4.21 | `~/.local/opt/kotlinc-2.4.21/kotlinc` | Apache-2.0 (`license/LICENSE.txt`) | Descargado de GitHub JetBrains, SHA-256 verificado |
| Gradle | 9.9.3 | `~/.local/opt/gradle-9.9.3` | Apache-2.0 (`LICENSE`) | Descargado de services.gradle.org, SHA-256 verificado |
| JUnit Platform Console Standalone | 6.1.3 | `~/.local/opt/arviko-descargas/junit-platform-console-standalone-6.1.3.jar` | EPL-2.0 | Maven Central, SHA-1 verificado |
| Python | 3.13 | `/usr/bin/python3` | PSF | Ya estaba; solo para auditar el proyecto original |
| Git | (sistema) | `/usr/bin/git` | GPLv2 | Ya estaba |

Los ZIP originales siguen en `~/.local/opt/arviko-descargas/` (≈210 MB) por si hay que
reinstalar sin volver a descargar; se pueden borrar cuando se quiera.

Dependencias que Gradle descarga a `~/.gradle/caches` (Maven Central / Gradle Plugin
Portal): plugin Kotlin JVM 2.4.21, JUnit 6.1.3 (BOM, Jupiter, Platform Launcher),
kotlin-test, `org.xerial:sqlite-jdbc` 3.54.1.0. Licencias en [LICENCIAS.md](LICENCIAS.md).

## Variables recomendadas (`~/.bashrc` o `~/.zshrc`, NO aplicadas automáticamente)

```bash
export JAVA_HOME="$HOME/.local/opt/jdk-17.0.21.1+2"
export PATH="$JAVA_HOME/bin:$HOME/.local/opt/kotlinc-2.4.21/kotlinc/bin:$HOME/.local/opt/gradle-9.9.3/bin:$PATH"
```

No he modificado los archivos de arranque de la shell: es un cambio fuera del
directorio del proyecto y conviene que lo decidas tú.

## Memoria

`gradle.properties` limita Gradle y el daemon de Kotlin a 1 GB cada uno y las pruebas a
512 MB. Durante la sesión había ~2 GB libres con el escritorio abierto; compilar el
motor con `kotlinc` tarda ~14 s.

## Análisis estático (no instalado esta noche)

- **detekt** (Apache-2.0) y **ktlint** (MIT) son las opciones habituales. Se dejaron
  fuera para no descargar más: el compilador ya avisa de código sospechoso y las
  advertencias se corrigieron. Añadirlos es una línea en `build.gradle.kts` cada uno.

## Android SDK: lo que hará falta (NO instalado, NO aceptada ninguna licencia)

El SDK, el NDK y las Build Tools se distribuyen bajo los *Android Software Development
Kit License Agreement* de Google, que **no se han aceptado**. Lista prevista, a
confirmar con las versiones vigentes el día que decidas instalar:

| Componente (`sdkmanager`) | Para qué | Notas |
|---|---|---|
| `cmdline-tools;latest` | Gestor del SDK | — |
| `platform-tools` | `adb` para el teléfono de pruebas | — |
| `platforms;android-36` (o la última estable) | `compileSdk` de la app | Las notas de AGP 8.13 citan API 36/36.1; AGP 9.1.x existe (abr 2026) |
| `build-tools;36.x` | Empaquetado del APK | La que pida la versión de AGP elegida |
| `platforms;android-34` | Ejemplo oficial de TDLib para Android | Según `example/android/README.md` de TDLib |
| `cmake;3.22.1` | Compilar TDLib | Según el mismo README |
| `ndk;<versión que fije TDLib>` | Compilar TDLib (C++17) | Comprobar alineación de 16 KB para Google Play |
| (opcional) imagen de emulador x86_64 | Probar sin teléfono | Pesada (~1–2 GB); con 8 GB de RAM es preferible un teléfono real |

Herramientas no-Google necesarias para compilar TDLib: PHP, perl, gperf, compilador C++17
(paquetes de Debian, requieren `sudo`) o Docker. Ninguna se instaló.

Alternativa sin el SDK que conviene valorar: **Room KMP** tiene destino JVM de
escritorio con `BundledSQLiteDriver` (`androidx.sqlite:sqlite-bundled`), que permitiría
probar entidades y DAO de Room en este ordenador. Esas bibliotecas son Apache-2.0 y se
descargan de Google Maven, no del SDK; aun así, no las instalé sin que lo revises
(ver [ROOM-FTS.md](ROOM-FTS.md)).
