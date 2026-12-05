# Publicar la 0.19.0 (copiar y pegar en tu terminal, en orden)

El APK ya está compilado y firmado: `~/Descargas/ARVIKO/arviko-prueba-0.19.0.apk`.
Está revisado: sin claves, sin el permiso de instalar apps y con tu firma de siempre.

**1. Guardar los cambios (commit):**

```bash
cd ~/Proyectos/ARVIKO-Android && git add -A -- . ':!.claude' ':!AUDITORIA_SEGURIDAD_ARVIKO.md' ':!INFORME-AUDITORIA-0.18.md' ':!README.md.bak-2026-12-02' && git commit -m "0.19: buscador mucho mejor, descargar versión nueva sin permiso de instalar, mal leída y compartir lista" -m "Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>"
```

**2. Encender el vigilante de subida** (si ya está encendido, no pasa nada):

```bash
pgrep -f vigilante-subida.sh >/dev/null || (nohup ~/Proyectos/ARVIKO-Android/scripts/vigilante-subida.sh >/dev/null 2>&1 & disown)
```

**3. Publicar en GitHub con las novedades** (usa `docs/notas-versiones/0.19.0.md`):

```bash
lista 0.19.0
```

**4. Ver que subió** (en menos de un minuto):

```bash
tail -5 ~/Descargas/ARVIKO/subidas.log
```

El vigilante sube el código y crea la versión en GitHub con:
- el APK `ARVIKO-Shop-beta-0.19.0.apk`;
- las novedades con formato;
- los pasos de instalación, incluido qué hacer si Play Protect avisa;
- la huella SHA-256.

Después avisa a tu bot con el enlace.

**Para probar el aviso:** abre ARVIKO 0.18 en tu teléfono.
- Si ya comprobó versiones hoy, la 0.18 no volverá a preguntar hasta mañana. Ve a **Ajustes → Acerca de → Buscar actualizaciones**.
- Desde la 0.19, ARVIKO pregunta al abrir si pasaron más de 6 horas.
