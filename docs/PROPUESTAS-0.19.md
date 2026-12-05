# Propuestas para la 0.19 (5 dic 2026)

## Aviso de Google Play Protect: «Aplicación dañina bloqueada»

Lo que vi en el APK 0.18.0, solo leyendo (nada enviado a Google, nada cambiado):

- **Permiso `REQUEST_INSTALL_PACKAGES` + descarga de un APK desde internet («Actualizar ahora»).**
  Es la señal más típica de un «dropper», es decir, una app que baja e instala otras.
  Es la causa más probable, aunque es una estimación: Google no dice qué regla salta.
  Entró en la 0.17/0.18, justo antes del aviso.
- **Bibliotecas nativas:**
  - `libarvk.so` (8 KB) guarda la clave oculta, y el código nativo con datos ocultos también puntúa como sospechoso;
  - `libtdjni.so` (TDLib, 20 MB) es un cliente de Telegram.
- **Origen:** una app nueva, fuera de Play, con una firma que Google no ha visto apenas y con pocos usuarios. Esto suma en contra.

Mitigaciones, de más a menos recomendada:

1. **Quitar `REQUEST_INSTALL_PACKAGES`.**
   - «Actualizar ahora» pasaría a abrir la página de la versión en el navegador. El navegador descarga el APK y Android lo instala como cualquier descarga.
   - Coste: un toque más para la persona.
   - Es lo que más probabilidades tiene de quitar el aviso. Recomendado.
2. **Pedir a Google que revise la app**, con el formulario de apelación de Play Protect para desarrolladores.
   - Hay que mandar el APK y explicar qué hace.
   - Solo con el OK de Roz, porque es enviar algo a Google.
   - Puede tardar días y no garantiza nada.
3. **Revisar si la clave puede vivir sin la biblioteca nativa `libarvk.so`**, por ejemplo solo con R8.
   - Menos seguro para la clave. No lo recomiendo hasta probar el punto 1.
4. **No cambiar la firma.** Una firma nueva obliga a desinstalar y empieza de cero ante Google.

No se puede prometer que el aviso desaparezca del todo: cualquier app fuera de Play puede recibirlo.

### Guía corta para quien lo vea

> Google avisa así de muchas apps que no vienen de Play Store. ARVIKO Shop no usa tus datos ni tu cuenta:
> 1. Toca **Más detalles**.
> 2. Toca **Instalar de todos modos**.
> 3. Si no aparece esa opción, abre Play Store → tu foto → **Play Protect** → ⚙️ y desactiva un momento
>    «Analizar apps con Play Protect». Instala y vuelve a activarlo.
>
> Descarga ARVIKO solo desde la página oficial de GitHub.

## Funciones nuevas (para que Roz elija; nada construido)

1. **Botón «mal leída»** (recomendado primero).
   - Hoy «Esto está mal» solo oculta la oferta.
   - La propuesta es que además guarde en el teléfono el texto de la oferta y el motivo: precio mal, producto mal o no es una venta.
   - Desde Ajustes se podría exportar a mano para mejorar el buscador con casos reales.
   - Riesgo bajo. Nunca sale solo del teléfono, porque no hay red para eso.
2. **Compartir lista de compras como texto bonito**, por WhatsApp o Telegram, con totales por moneda. Ya existe una base («se comparte sin teléfonos»): sería pulirla. Riesgo bajo.
3. **Ahorro de datos**: que la sincronización de grupos solo corra con wifi o a una hora fija. Hay que medirlo en el teléfono. Riesgo medio, porque toca TDLib.
4. **«Precio justo»**: junto a cada oferta, si está por encima o por debajo de lo normal en tus grupos esa semana. Los datos ya existen en Tendencias. Riesgo bajo.
5. **Búsquedas sugeridas** al abrir: lo que más se busca y lo que más bajó. Riesgo bajo.

Orden recomendado: 1, 2, 4, 5 y después 3.

## Hecho en esta vuelta (5 dic 2026, sin APK ni commit)

- **Sin el permiso de instalar apps.**
  - «Descargar la versión nueva» busca el enlace directo del APK de esa versión y lo abre en el navegador: un toque y se descarga.
  - Antes muestra 3 pasos, la huella SHA-256 (se puede copiar) y qué hacer si Play Protect avisa.
  - Si no encuentra el archivo, abre la página de esa versión, no la lista general.
- **«Esto está mal»** pregunta qué está mal: precio, producto, no es una venta, repetida u otra cosa.
  - En Ajustes → Alertas se ve el motivo de cada oferta oculta.
  - El botón «Enviar ejemplos para mejorar ARVIKO» comparte los ejemplos a mano, sin nombres de grupo.
- **Compartir la lista**:
  - organizada por grupo, con casillas ☐, el precio de cada cosa ya multiplicado por las unidades y el total por moneda;
  - los nombres llevan tildes («Teléfono Samsung A15»).

## Ideas para la próxima versión (nada construido; Roz elige)

Ordenadas por lo que más ayuda con menos riesgo:

1. **Búsquedas sugeridas al abrir**: botones con lo más buscado y lo que más bajó de precio.
   - La pantalla vacía se vuelve útil en un toque. Riesgo bajo.
2. **«¿Quisiste decir…?»** cuando una búsqueda no trae nada (por ejemplo «aseite» → «aceite»).
   - El corrector ya existe. Riesgo bajo.
3. **«Precio justo»** junto a cada oferta: barato, normal o caro frente a tus grupos esa semana.
   - Los datos ya están en Tendencias. Riesgo bajo.
4. **Filtro «Solo con precio» encendido por defecto.** Muchas ofertas sin precio hacen ruido.
   - Riesgo: alguien puede no ver una oferta; el filtro se apaga en un toque.
5. **Comparar por modelo de teléfono.** Ahora que la app reconoce el modelo, comparar solo Samsung A15 con Samsung A15. Riesgo bajo.
6. **Medir la velocidad en un teléfono sencillo** y acelerar lo lento.
   - En la laptop, «olla» tarda 0,9 s y «ropa» 0,5 s.
   - Hace falta el teléfono de Roz para medir. Riesgo bajo.
7. **Ahorro de datos**: sincronizar grupos solo con Wi-Fi o a una hora fija. Riesgo medio, porque toca TDLib.
8. **Limpieza**: borrar `app/src/main/res/xml/actualizacion_rutas.xml`, que ya no se usa. Es borrar un archivo, así que necesita el OK de Roz.

Decidido (5 dic 2026): el `applicationId` se queda en `arviko.app.prueba`. Ya hay personas probando y cambiarlo les obligaría a desinstalar.
