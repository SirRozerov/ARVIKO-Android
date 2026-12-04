#!/usr/bin/env bash
# Marca una versión como lista para que el vigilante la suba a GitHub y la mande a tu bot.
# Uso: lista 0.17.0 "Qué trae esta versión"
# Antes de marcar comprueba que exista el APK publicable y que NO lleve tus claves de Telegram
# (el vigilante y subir-version.sh lo vuelven a comprobar).
set -euo pipefail
RAIZ="$(cd "$(dirname "$(readlink -f "${BASH_SOURCE[0]}")")/.." && pwd)"
DIR="$HOME/Descargas/ARVIKO"
VERSION="$(printf '%s' "${1:?Uso: lista 0.17.0 \"notas\"}" | tr -cd '0-9.')"
NOTAS="${2:-ARVIKO $VERSION}"
APK="$DIR/arviko-prueba-$VERSION.apk"
[ -f "$APK" ] || { echo "No existe $APK" >&2; exit 1; }
HASH="$(awk -F= '/^telegram.api_hash=/{print $2}' "$RAIZ/local.properties" 2>/dev/null | tr -d ' \r')"
if [ -n "$HASH" ] && [ "$(unzip -p "$APK" 2>/dev/null | grep -acF "$HASH" || true)" != "0" ]; then
  echo "¡Ese APK lleva tus claves de Telegram! No se marca." >&2; exit 1
fi
pgrep -f vigilante-subida.sh >/dev/null || echo "Aviso: el vigilante está apagado; enciéndelo para que la suba."
printf '%s\n%s\n' "$VERSION" "$(printf '%s' "$NOTAS" | tr '\n' ' ' | head -c 300)" > "$DIR/version-lista"
echo "Marcada la $VERSION: el vigilante la subirá en menos de un minuto (mira $DIR/subidas.log)."
