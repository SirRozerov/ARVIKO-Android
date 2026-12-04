# Decisiones técnicas (registro)

Formato breve: decisión · motivo · alternativa descartada. Las decisiones fundamentales
del proyecto (Android nativo, Kotlin, Compose, TDLib, solo grupos, procesamiento local,
sin IA, Room/FTS) están decididas y no se discuten aquí.

| # | Decisión | Motivo | Alternativa descartada |
|---|---|---|---|
| D1 | Motor en módulo Kotlin/JVM puro (`:motor`) | Probar sin Android SDK; reutilizable en la app | Escribir directamente en el módulo Android |
| D2 | JDK 17 (Temurin ya instalado) | Ya estaba en el equipo; compatible con AGP actual; cero descargas | JDK 21 completo (otra descarga de ~190 MB) |
| D3 | Kotlin 2.4.21, Gradle 9.9.3, JUnit 6.1.3 | Últimas estables publicadas a 2 dic 2026 | Versiones antiguas |
| D4 | Todas las regex sobre un único texto normalizado | Elimina el fallo de desplazamientos por emojis | Mapear posiciones entre original y limpio |
| D5 | Precio por puntuación de candidatos y tramos excluidos | Explica cada decisión; evita «años» y envases como precio | Filtro fijo 1900–2100 de Python |
| D6 | Corrector conservador (sin cambiar primera letra, sin palabras ≤ 4, sin empates) | Prefiere no reconocer a reconocer mal | Corrección agresiva por distancia |
| D7 | `RESERVADO` como estado propio | No es lo mismo que agotado | Tratarlo como no disponible (Python) |
| D8 | Separar productos relacionados en la búsqueda (`relacionados`) | «pollo» no debe comparar precio con «pechuga» | Mezclar (Python incluía pechuga al buscar pollo) |
| D9 | FTS4 en el prototipo | Es lo que Room soporta en todos los drivers; FTS5 requiere `BundledSQLiteDriver` | FTS5 directamente |
| D10 | Indexar texto ya normalizado | No depender de `remove_diacritics` del tokenizador (varía por versión de SQLite) | Tokenizador `unicode61 remove_diacritics=2` |
| D11 | Nombre de paquete provisional `arviko.motor` | No hay dominio registrado; el `applicationId` definitivo se decidirá al crear la app | `org.arviko` (implicaría poseer el dominio) |
| D12 | Sin licencia elegida | Requiere decisión del proyecto (ver LICENCIAS.md) | Elegir una por defecto |
| D13 | Git local inicializado, sin remoto ni push | Historial de cambios sin publicar nada | No usar control de versiones |
