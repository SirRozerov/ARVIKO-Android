#!/usr/bin/env bash
# Marca una versión como lista para que el vigilante la suba a GitHub y la mande a tu bot.
# Uso: lista 0.18.1                 usa docs/notas-versiones/0.18.1.md (ver PLANTILLA.md en esa carpeta)
#      lista 0.18.1 "Qué trae"       o el texto que escribas (se conservan los saltos de línea y las viñetas)
#      lista 0.18.1 archivo.md       o el archivo que indiques
# Las notas completas (título, instalación, SHA-256, aviso de Telegram) las arma scripts/notas-release.sh.
# Antes de marcar comprueba que exista el APK publicable y que NO lleve tus claves de Telegram
# (el vigilante y subir-version.sh lo vuelven a comprobar).
set -euo pipefail
RAIZ="$(cd "$(dirname "$(readlink -f "${BASH_SOURCE[0]}")")/.." && pwd)"
DIR="$HOME/Descargas/ARVIKO"
VERSION="$(printf '%s' "${1:?Uso: lista 0.18.1 [\"notas\" | archivo.md]}" | tr -cd '0-9.')"
APK="$DIR/arviko-prueba-$VERSION.apk"
[ -f "$APK" ] || { echo "No existe $APK" >&2; exit 1; }
HASH="$(awk -F= '/^telegram.api_hash=/{print $2}' "$RAIZ/local.properties" 2>/dev/null | tr -d ' \r')"
if [ -n "$HASH" ] && [ "$(unzip -p "$APK" 2>/dev/null | grep -acF "$HASH" || true)" != "0" ]; then
  echo "¡Ese APK lleva tus claves de Telegram! No se marca." >&2; exit 1
fi
pgrep -f vigilante-subida.sh >/dev/null || echo "Aviso: el vigilante está apagado; enciéndelo para que la suba."
# Las notas se guardan en su propio archivo (con sus saltos de línea); el marcador solo lleva la ruta.
NOTAS_F="$DIR/notas-$VERSION.md"
if [ -n "${2:-}" ] && [ -f "$2" ]; then cp "$2" "$NOTAS_F"
elif [ -n "${2:-}" ]; then printf '%s\n' "$2" > "$NOTAS_F"
elif [ -f "$RAIZ/docs/notas-versiones/$VERSION.md" ]; then cp "$RAIZ/docs/notas-versiones/$VERSION.md" "$NOTAS_F"
else echo "Faltan las notas: escribe docs/notas-versiones/$VERSION.md (copia PLANTILLA.md) o pásalas entre comillas." >&2; exit 1
fi
printf '%s\n%s\n' "$VERSION" "$NOTAS_F" > "$DIR/version-lista"
echo "Marcada la $VERSION: el vigilante la subirá en menos de un minuto (mira $DIR/subidas.log)."
