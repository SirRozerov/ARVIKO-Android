# Arquitectura

## Hoy (2 dic 2026): núcleo JVM sin Android ni Telegram

```
ARVIKO-Android/
├── settings.gradle.kts           módulos :motor y :almacenamiento-jvm
├── build.gradle.kts              plugin Kotlin (apply false)
├── gradle/libs.versions.toml     catálogo de versiones
├── gradle.properties             límites de memoria para 8 GB
├── gradlew, gradle/wrapper/      wrapper Gradle 9.9.3
├── motor/                        Kotlin puro, sin dependencias
│   └── src/main/kotlin/arviko/motor/
│       ├── modelo/               datos inmutables (Oferta, Precio, Cantidad…)
│       ├── normalizacion/        Texto, Lexico, Corrector, Canonizador, Privacidad
│       ├── extraccion/           Numeros, Cantidades, Precios, Disponibilidades, Fechas, ExtractorOfertas
│       ├── reglas/               ClasificadorRespuesta, Deduplicador, Comparador
│       ├── busqueda/             Consulta, InterpreteConsulta, MotorBusqueda
│       ├── importacion/          ImportadorTelegramDesktop, Json (sin dependencias)
│       └── cumplimiento/         FiltroCumplimiento (reglas v1, sin TDLib)
├── almacenamiento-jvm/           prototipo SQLite + FTS4 (sqlite-jdbc), referencia para Room
├── scripts/                      probar-sin-gradle.sh, demo.sh
└── docs/
```

Dependencias permitidas: `modelo` ← `normalizacion` ← `extraccion` ← `reglas` ← `busqueda`.
Nada del motor conoce Android, Telegram, SQLite ni la interfaz.

## Objetivo: app Android (cuando se resuelvan los bloqueos)

```mermaid
flowchart TB
  subgraph app[":app — Android + Jetpack Compose"]
    UI[Pantallas Compose] --> VM[ViewModels + StateFlow]
  end
  subgraph dominio[":motor — Kotlin puro (este repositorio)"]
    EX[ExtractorOfertas] --> RG[Reglas: dedup, comparación]
    IC[InterpreteConsulta]
  end
  subgraph datos[":datos-android — Room"]
    REPO[Repositorios] --> DAO[DAO + FTS4/FTS5]
    DAO --> DB[(SQLite cifrada<br/>SQLCipher)]
  end
  subgraph tg[":telegram — TDLib (BLOQUEADO)"]
    GW[TelegramGateway<br/>Flow de actualizaciones] --> FIL[Filtro de cumplimiento<br/>grupo ≠ canal, no vinculado,<br/>no difusión, no protegido, can_be_saved]
    TD[TDLib JNI<br/>use_message_database=false] --> GW
  end
  IMP[Importador JSON<br/>Telegram Desktop] --> REPO
  VM --> REPO
  VM --> IC
  FIL --> REPO
  REPO --> EX
  WM[WorkManager] --> REPO
  KS[Android Keystore] -.claves.-> DB
  KS -.clave.-> TD
```

Capas:

1. **UI (Compose)**: sin lógica de negocio; estados `Cargando / Vacío / Contenido / Error`.
2. **ViewModels**: exponen `StateFlow<EstadoPantalla>`; corrutinas en `viewModelScope`.
3. **Dominio (`:motor`)**: funciones puras y deterministas → se prueban en JVM.
4. **Datos (`:datos-android`)**: Room como única fuente de verdad persistente.
5. **Fuentes**: TDLib (bloqueada) e importador JSON (vía alternativa recomendada por el estudio v4).

## Flujo de un mensaje (futuro)

```mermaid
sequenceDiagram
  participant TD as TDLib
  participant GW as TelegramGateway
  participant F as Filtro cumplimiento
  participant R as Repositorio
  participant M as Motor (:motor)
  participant DB as Room
  TD->>GW: updateNewMessage(chat_id, message)
  GW->>F: ¿grupo seleccionado? ¿protegido? ¿can_be_saved? ¿is_channel_post?
  alt no cumple
    F-->>GW: descartar (no se guarda nada)
  else cumple
    F->>R: guardarMensaje(texto)
    R->>M: extraer(publicacion)
    M-->>R: ofertas[]
    R->>DB: transacción: mensaje + ofertas (FTS por trigger)
  end
  TD->>GW: updateMessageContent / updateDeleteMessages
  GW->>R: re-extraer / borrar (cascada)
```

## Principios de diseño

- **El motor es la referencia**: cada regla tiene una prueba JVM; Room solo persiste.
- **Inmutabilidad**: `data class` sin estado mutable compartido; fácil de usar desde corrutinas.
- **Sin magia de red**: nada sale del teléfono salvo lo que TDLib necesite para Telegram.
- **Borrar es fácil**: cascadas `ON DELETE` para que desactivar un grupo o cerrar sesión no deje restos.
