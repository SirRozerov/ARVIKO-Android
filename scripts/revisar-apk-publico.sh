#!/usr/bin/env bash
# Revisa que un APK se pueda publicar en el repositorio PÚBLICO: que no lleve tus claves personales de
# Telegram (api_hash ni api_id), el token del bot, la clave oficial en claro, rutas ni correos personales.
# No muestra ningún secreto: solo dice qué falló. Sale con error si encuentra algo.
#
# Uso: ./scripts/revisar-apk-publico.sh ruta/al.apk
set -euo pipefail
RAIZ="$(cd "$(dirname "$(readlink -f "${BASH_SOURCE[0]}")")/.." && pwd)"
APK="${1:?Indica el APK}"
[ -f "$APK" ] || { echo "No existe $APK" >&2; exit 1; }
TMP="$(mktemp -d)"; trap 'rm -rf "$TMP"' EXIT
unzip -qq -o "$APK" -d "$TMP/apk"
fallos=0
# Cuenta coincidencias (no «grep -q»: con pipefail cortaría la lectura y fallaría en silencio).
contiene() { [ -n "$1" ] && [ "$(grep -racF -- "$1" "$TMP/apk" 2>/dev/null | awk -F: '{s+=$NF} END{print s+0}')" != "0" ]; }
PROPS="$RAIZ/local.properties"
HASH="$(awk -F= '/^telegram.api_hash=/{print $2}' "$PROPS" 2>/dev/null | tr -d ' \r')"
ID="$(awk -F= '/^telegram.api_id=/{print $2}' "$PROPS" 2>/dev/null | tr -d ' \r')"
TOKEN="$(cat "$HOME/.config/arviko/bot.token" 2>/dev/null || true)"
contiene "$HASH" && { echo "✗ lleva el api_hash de Telegram"; fallos=1; } || echo "✓ sin api_hash"
# El api_id es un número: en el APK iría en BuildConfig como constante; se busca como texto y en el DEX.
enDex() { python3 -I -c 'import sys,struct,glob
n=int(sys.argv[1]); b=struct.pack("<i",n)
print(sum(open(f,"rb").read().count(b) for f in glob.glob(sys.argv[2]+"/*.dex")))' "$1" "$TMP/apk"; }
if [ -n "$ID" ] && { contiene "$ID" || [ "$(enDex "$ID")" != "0" ]; }; then echo "✗ aparece el número del api_id"; fallos=1; else echo "✓ sin api_id"; fi
contiene "$TOKEN" && { echo "✗ lleva el token del bot"; fallos=1; } || echo "✓ sin token del bot"
# Clave oficial de ARVIKO Shop (desde la 0.18): puede ir en el APK, pero NUNCA en claro. Si el
# api_hash oficial aparece tal cual, algo falló en el enmascarado (capa 2) y no se publica.
OFICIAL="$(awk -F= '/^api_hash=/{print $2}' "$HOME/.config/arviko/clave-oficial.properties" 2>/dev/null | tr -d ' \r')"
if [ -n "$OFICIAL" ]; then
  { contiene "$OFICIAL" || contiene "$(printf '%s' "$OFICIAL" | tr 'a-f' 'A-F')"; } \
    && { echo "✗ lleva la clave oficial SIN enmascarar"; fallos=1; } || echo "✓ clave oficial nunca en claro"
fi
# (Las rutas /home/runner de TDLib vienen de su compilación en GitHub Actions: no son de este equipo.)
for p in "/home/$USER" "rozerov@"; do
  contiene "$p" && { echo "✗ contiene «$p»"; fallos=1; }
done
# El correo del PROYECTO (arviko.app@gmail.com, botón «Escribir por correo» de la 0.20) sí va en el APK;
# El de TDLib (arseny30@gmail.com) es su aviso de copyright público, obligatorio en «Ver licencias» (0.21).
# Cualquier otro @gmail.com sería un correo personal y no se publica.
otros="$(grep -raoE -- '[A-Za-z0-9._%+-]+@gmail\.com' "$TMP/apk" 2>/dev/null | sed 's/^[^:]*://' | grep -vxF -e 'arviko.app@gmail.com' -e 'arseny30@gmail.com' | sort -u | head -3 || true)"
[ -n "$otros" ] && { echo "✗ contiene un correo @gmail.com que no es el del proyecto"; fallos=1; }
[ $fallos -eq 0 ] && echo "✓ sin rutas de este equipo ni correos personales"
exit $fallos
