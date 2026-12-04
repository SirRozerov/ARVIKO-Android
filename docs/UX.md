# Especificación de pantallas y experiencia de usuario

Plataforma: Android, Jetpack Compose, Material 3. **Identidad:** se usa el logo
aprobado de ARVIKO sin modificarlo; el archivo no está en este equipo, así que la paleta
se definirá extrayendo sus colores (tokens `primary`, `secondary`, `surface`) cuando se
incorpore. No se ha generado ningún logo nuevo.

## Navegación

```mermaid
flowchart LR
  Inicio[Bienvenida] --> Conectar[Conectar Telegram]
  Conectar --> Auth[Autenticación<br/>teléfono · código · 2FA · QR]
  Auth --> Grupos[Selección de grupos]
  Grupos --> Sync[Primera sincronización]
  Sync --> Buscar
  subgraph Principal[Barra inferior]
    Buscar[Buscar] --- Historial[Historial] --- GruposTab[Grupos] --- Ajustes[Ajustes]
  end
  Buscar --> Resultados --> Detalle[Detalle de oferta] --> Visor[Visor del mensaje en su grupo]
  Resultados --> Comparar[Comparación]
  Ajustes --> Privacidad --> Datos[Gestión de datos]
  Inicio -.-> Importar[Importar JSON de Telegram Desktop]
```

Mientras TDLib esté bloqueado, la ruta disponible es **Bienvenida → Importar JSON → Buscar**.

## Pantallas

| Pantalla | Contenido | Acciones | Estados especiales |
|---|---|---|---|
| **Bienvenida** | Logo, qué hace ARVIKO en 3 líneas, aviso «Usa la API de Telegram. ARVIKO no es una app oficial de Telegram», «Todo se procesa en tu teléfono» | Conectar Telegram · Importar archivo · Leer privacidad | — |
| **Conectar Telegram** | Explicación de qué datos se leen (solo grupos que elijas), qué no (canales, chats privados, protegidos) | Continuar | Sin red: mensaje y reintento |
| **Autenticación** | Paso a paso según el estado de TDLib: país + teléfono, código, contraseña 2FA, o QR | Enviar, reenviar código, cambiar número | Código incorrecto, `FLOOD_WAIT` con cuenta atrás, número bloqueado |
| **Selección de grupos** | Lista de grupos elegibles con interruptor (todos apagados al inicio); sección plegada «No disponibles» con el motivo (canal, vinculado, difusión, protegido) | Buscar grupo, activar/desactivar | Ningún grupo: explicación; desactivar avisa de que se borran sus datos |
| **Sincronización** | Progreso por grupo (mensajes leídos, ofertas encontradas), profundidad elegida (7/30/90 días) | Pausar, continuar en segundo plano | Error por grupo sin bloquear al resto; límite de Telegram con cuenta atrás |
| **Buscar** | Barra con ejemplos («arroz hasta 3000 cup», «pollo por kilo»), chips de filtros (moneda, precio, fecha, grupo, solo disponibles), búsquedas recientes | Buscar, voz (opcional, local) | Base vacía: invitación a elegir grupos/importar |
| **Resultados** | Tarjetas agrupadas por moneda: producto, precio, cantidad, **precio unitario**, grupo, fecha, disponibilidad, avisos (moneda ambigua, sin cantidad); sección «Relacionados»; chip de dudas («¿En qué moneda?») | Ordenar, filtrar, comparar, abrir detalle | Sin resultados: sugerencias (quitar filtro, corrección «¿quisiste decir aceite?») |
| **Detalle de oferta** | Datos extraídos con su confianza, texto del mensaje, posibles duplicados, otras ofertas del mismo producto | Abrir en el visor, abrir en Telegram, seguir producto | Datos incompletos marcados «no indicado» |
| **Comparación** | Tabla por (moneda, magnitud) ordenada por precio unitario; no comparables aparte con el motivo | Cambiar unidad mostrada (kg/lb) | Una sola oferta: «no hay con qué comparar» |
| **Visor del grupo** | Mensajes en orden con fecha, ediciones y borrados reflejados (requisito de cumplimiento) | Saltar al mensaje de la oferta | Mensaje borrado: «este mensaje ya no existe» |
| **Historial** | Búsquedas anteriores y productos seguidos con su evolución de precio (gráfico simple por moneda) | Repetir, borrar historial | Vacío: explicación |
| **Configuración** | Retención, profundidad de sincronización, frecuencia en segundo plano, solo Wi-Fi, proxy, tema, idioma | — | — |
| **Privacidad** | Qué se guarda y qué no, dónde, cifrado, exclusión de copias, sin IA, sin anuncios, enlace al código | — | — |
| **Gestión de datos** | Espacio usado por grupo; borrar grupo, borrar antiguos, borrar todo y cerrar sesión | Cada acción con confirmación explícita | Sin red al cerrar sesión: aviso de sesión activa en servidor |

## Estados comunes

- **Carga**: esqueletos (placeholders) en listas; nunca bloquear toda la pantalla salvo en autenticación.
- **Vacío**: ilustración neutra (sin variar el logo), una frase y una acción.
- **Error**: qué pasó, qué puede hacer el usuario, botón de reintento; errores técnicos solo en un detalle plegable.
- **Sin conexión**: banner fijo «Sin conexión: buscando en lo ya guardado (actualizado hace X)». La búsqueda, los resultados, el detalle y el visor de mensajes guardados funcionan sin red.

## Accesibilidad

- Contraste mínimo WCAG AA (4,5:1 texto normal) verificado sobre la paleta del logo.
- Todas las acciones con `contentDescription`; precios leídos completos por TalkBack («dos mil quinientos pesos cubanos, cinco libras»).
- Objetivos táctiles ≥ 48 dp; texto escalable hasta 200 % sin cortar precios.
- No transmitir información solo por color (disponibilidad con icono + texto).
- Soporte de teclado/D-pad en tablets y Chromebooks.

## Diseño adaptable

- Teléfono: barra inferior y una columna.
- Plegables/tablets (`WindowSizeClass` mediana/expandida): `NavigationRail` y vista lista-detalle (resultados a la izquierda, detalle a la derecha).
- Orientación horizontal sin pérdida de estado (`rememberSaveable`, ViewModel).
- Modo oscuro derivado de la misma paleta.

## Textos

Español neutro con vocabulario local (CUP, MLC, «libra»). Formato de números español
(1 234,56) y fechas dd/mm. Nunca afirmar disponibilidad: «Publicado el 24/11; puede no estar disponible».
