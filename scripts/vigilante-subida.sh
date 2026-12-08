#!/usr/bin/env bash
# Vigilante de subidas: cuando aparece el marcador ~/Descargas/ARVIKO/version-lista, sube ESA versión
# en el repositorio PÚBLICO con scripts/subir-version.sh (una sola vez por versión) y lo anota en el registro.
# Nunca sube el APK de «ARVIKO + Telegram» (lleva claves). No guarda credenciales: usa la sesión de `gh`.
#
# Marcador (2 líneas):   0.18.1
#                        ruta del archivo de novedades (lo escribe lista.sh; conserva el formato)
# Arrancar:  nohup ~/Proyectos/ARVIKO-Android/scripts/vigilante-subida.sh >/dev/null 2>&1 &
# Detener:   pkill -f vigilante-subida.sh
# Seguridad: enciéndelo solo cuando vayas a publicar y apágalo después. Mientras está encendido,
# cualquier programa de tu usuario podría crear el marcador.
set -uo pipefail
RAIZ="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
DIR="$HOME/Descargas/ARVIKO"
MARCA="$DIR/version-lista"
LOG="$DIR/subidas.log"
touch "$LOG"
echo "$(date '+%F %T') vigilante arrancado" >> "$LOG"
while true; do
  if [ -f "$MARCA" ]; then
    VERSION="$(sed -n 1p "$MARCA" | tr -cd '0-9.')"
    NOTAS="$(sed -n 2p "$MARCA" | head -c 300)"
    # Las notas se publican: solo se aceptan archivos de notas de ARVIKO (los que deja lista.sh o los de
    # docs/notas-versiones), nunca otro archivo del equipo (auditoría de seguridad 0.19, R-1).
    if [ -n "$NOTAS" ]; then
      REAL="$(realpath -e -- "$NOTAS" 2>/dev/null || true)"
      case "$REAL" in
        "$(realpath "$DIR")"/notas-*.md|"$(realpath "$RAIZ")"/docs/notas-versiones/*.md) NOTAS="$REAL" ;;
        *) echo "$(date '+%F %T') notas rechazadas (fuera de las carpetas de notas): $NOTAS" >> "$LOG"; NOTAS="" ;;
      esac
    fi
    if [ -z "$VERSION" ]; then
      echo "$(date '+%F %T') marcador sin versión: ignorado" >> "$LOG"; mv "$MARCA" "$MARCA.invalida"
    elif grep -q "^SUBIDA $VERSION\$" "$LOG"; then
      echo "$(date '+%F %T') $VERSION ya estaba subida" >> "$LOG"; rm -f "$MARCA"
    elif [ ! -f "$DIR/arviko-prueba-$VERSION.apk" ]; then
      echo "$(date '+%F %T') falta $DIR/arviko-prueba-$VERSION.apk" >> "$LOG"; mv "$MARCA" "$MARCA.fallida"
    else
      echo "$(date '+%F %T') subiendo $VERSION…" >> "$LOG"
      if [ -z "$NOTAS" ]; then
        echo "$(date '+%F %T') $VERSION sin notas válidas: no se sube" >> "$LOG"; mv "$MARCA" "$MARCA.fallida"
      elif "$RAIZ/scripts/subir-version.sh" "$VERSION" "$NOTAS" >> "$LOG" 2>&1; then
        echo "SUBIDA $VERSION" >> "$LOG"; rm -f "$MARCA"
        # Aviso al teléfono por el bot SOLO con el enlace (el APK se descarga de GitHub).
        if [ -f "$HOME/.config/arviko/bot.token" ] && [ -f "$HOME/.config/arviko/bot.chat" ]; then
          "$RAIZ/scripts/avisar-bot.sh" "ARVIKO Shop $VERSION publicada: https://github.com/SirRozerov/ARVIKO-Android/releases/tag/v$VERSION" >> "$LOG" 2>&1 || true
        fi
      else
        echo "$(date '+%F %T') ERROR al subir $VERSION (ver arriba)" >> "$LOG"; mv "$MARCA" "$MARCA.fallida"
      fi
    fi
  fi
  sleep 60
done
