# Guía para desarrolladores

ARVIKO es una app Android nativa (Kotlin + Jetpack Compose) con un núcleo en Kotlin puro.

## Normas del proyecto

- **Privacidad ante todo.** Nunca se guarda quién publica, su nombre ni su contacto; teléfonos,
  menciones, correos y enlaces se depuran antes de guardar.
- **Nunca subas al repositorio** exportaciones de Telegram, bases de datos ni análisis de
  grupos reales. `.gitignore` los bloquea; no lo debilites. Las pruebas usan textos inventados
  que imitan los anuncios reales.
- La app solo usa Internet para «Buscar actualizaciones» (una petición GET a la API pública de
  lanzamientos de GitHub cuando el usuario pulsa el botón; sin tokens ni datos del usuario). Ningún
  otro uso de la red sin una decisión explícita del proyecto.
- Todo es local: sin servidor y sin IA sobre los mensajes.
- Cada regla nueva del lector de anuncios lleva su prueba en `motor/src/test`.
- Las claves de Telegram (`api_id`, `api_hash`), si se usan, van en `local.properties`, que no se sube.

## Estructura

| Módulo | Qué contiene |
|---|---|
| `motor/` | Kotlin puro: normalización, léxico, extracción de ofertas, detalles, duplicados, búsqueda, tendencias, importador JSON |
| `datos/` | Room (KMP: JVM y Android): esquema, consultas, importación, tendencias, guardados |
| `app/` | App Android con Jetpack Compose |
| `cli/` | Orden `arviko` para importar y buscar desde la terminal |
| `almacenamiento-jvm/` | Prototipo SQLite anterior a Room (referencia) |
| `docs/` | Arquitectura, datos, motor, seguridad, licencias, decisiones |

Dependencias internas del motor: `modelo` ← `normalizacion` ← `extraccion` ← `reglas` ← `busqueda`.

## Requisitos

- JDK 17.
- Gradle 9.9.3 (o `./gradlew`, que lo descarga la primera vez).
- Android SDK con la plataforma 37.1 para compilar `:app` (indica su ruta en `local.properties` con `sdk.dir=`).

## Compilar y probar

```bash
./gradlew :motor:test :datos:jvmTest :almacenamiento-jvm:test
./gradlew :app:assembleDebug
./scripts/demo.sh "Arroz 5 kg 3000 cup"
```

## Probar con una exportación desde la terminal

Guarda la exportación **fuera del repositorio**.

```bash
./scripts/arviko importar /ruta/a/result.json
./scripts/arviko buscar "arroz hasta 3000 cup"
./scripts/arviko recalcular
./scripts/arviko ayuda
```

## Publicar una copia limpia

`scripts/preparar-publicacion.sh` crea una copia sin análisis de grupos reales ni registros
locales y revisa que no haya rutas personales ni correos. `scripts/actualizar-copia-github.sh`
pone al día esa copia antes de subirla.

## Licencia

GPL-3.0 (ver [LICENSE](LICENSE) y [docs/LICENCIAS.md](docs/LICENCIAS.md)). Al contribuir aceptas
que tu código se publique bajo esa licencia.
