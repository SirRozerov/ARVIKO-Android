#!/usr/bin/env bash
# Envía un APK publicable a tu chat privado con tu bot de Telegram (para instalarlo en el teléfono).
# Antes comprueba que el APK NO lleva tus claves de Telegram. El token del bot y tu chat id están
# solo en ~/.config/arviko/bot.token y ~/.config/arviko/bot.chat (permisos 600), nunca en el repositorio.
#
# Uso:  enviar-apk-telegram.sh --chat          guarda tu chat id (antes escribe /start a tu bot)
#       enviar-apk-telegram.sh <apk> [texto]   envía el APK
set -euo pipefail
RAIZ="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
CONF="$HOME/.config/arviko"
TOKEN_F="$CONF/bot.token"; CHAT_F="$CONF/bot.chat"
[ -f "$TOKEN_F" ] || { echo "Falta $TOKEN_F (guarda el token del bot, ver instrucciones)." >&2; exit 1; }
[ "$(stat -c %a "$TOKEN_F")" = "600" ] || { echo "$TOKEN_F debe tener permisos 600: chmod 600 $TOKEN_F" >&2; exit 1; }
TOKEN="$(tr -d ' \r\n' < "$TOKEN_F")"
API="https://api.telegram.org/bot$TOKEN"
# El token nunca va en la línea de órdenes de curl (se vería con «ps»): la URL entra por un descriptor.
url() { printf 'url = "%s/%s"\n' "$API" "$1"; }

if [ "${1:-}" = "--chat" ]; then
  # El chat privado más reciente que escribió al bot (tú, con /start).
  ID="$(curl -s --max-time 30 -K <(url getUpdates) | python3 -I -c '
import json,sys
d=json.load(sys.stdin); ids=[u["message"]["chat"]["id"] for u in d.get("result",[]) if "message" in u and u["message"]["chat"]["type"]=="private"]
print(ids[-1] if ids else "")')"
  if [ -z "$ID" ]; then
    # Diagnóstico sin mostrar el token: a qué bot pertenece y si tiene un webhook que se quede los mensajes.
    BOT="$(curl -s --max-time 30 -K <(url getMe) | python3 -I -c 'import json,sys; d=json.load(sys.stdin); print("@"+d["result"]["username"] if d.get("ok") else "")' 2>/dev/null || true)"
    [ -n "$BOT" ] || { echo "Telegram no acepta ese token (o no hay conexión). Vuelve a guardarlo." >&2; exit 1; }
    HOOK="$(curl -s --max-time 30 -K <(url getWebhookInfo) | python3 -I -c 'import json,sys; print("si" if json.load(sys.stdin)["result"].get("url") else "no")' 2>/dev/null || true)"
    echo "El token es de $BOT, pero no le ha llegado ningún mensaje tuyo (webhook: $HOOK)." >&2
    echo "Abre https://t.me/${BOT#@} , pulsa «Iniciar» o escribe «hola», y repite este comando." >&2
    exit 1
  fi
  umask 077; echo "$ID" > "$CHAT_F"; chmod 600 "$CHAT_F"; echo "Chat guardado."; exit 0
fi

if [ "${1:-}" = "--imagen" ]; then
  # Imágenes (vistas para el canal): como documento, para que lleguen sin perder calidad.
  IMG="${2:?Indica la imagen}"
  case "$IMG" in *.png|*.jpg|*.jpeg|*.gif) ;; *) echo "Solo imágenes .png, .jpg o .gif." >&2; exit 1;; esac
  [ -f "$CHAT_F" ] || { echo "Falta tu chat id: ejecuta  $0 --chat" >&2; exit 1; }
  CODIGO="$(curl -s --max-time 600 -o /dev/null -w '%{http_code}' -K <(url sendDocument) \
    --form-string "chat_id=$(cat "$CHAT_F")" --form-string "caption=${3:-$(basename "$IMG")}" -F "document=@$IMG")"
  [ "$CODIGO" = "200" ] && { echo "Imagen enviada: $(basename "$IMG")"; exit 0; } || { echo "No se pudo enviar (código $CODIGO)." >&2; exit 1; }
fi

APK="${1:?Indica el APK}"; TEXTO="${2:-$(basename "$APK")}"
[ -f "$CHAT_F" ] || { echo "Falta tu chat id: ejecuta  $0 --chat" >&2; exit 1; }
case "$(basename "$APK")" in *NO-SUBIR*) echo "Ese APK es personal (NO-SUBIR): no se envía." >&2; exit 1;; esac
HASH="$(awk -F= '/^telegram.api_hash=/{print $2}' "$RAIZ/local.properties" 2>/dev/null | tr -d ' \r')"
if [ -n "$HASH" ] && [ "$(unzip -p "$APK" 2>/dev/null | grep -acF "$HASH" || true)" != "0" ]; then echo "¡El APK lleva tus claves de Telegram! No se envía." >&2; exit 1; fi
SHA="$(sha256sum "$APK" | cut -c1-64)"
# Nombre con el que llega: ARVIKO-Shop-X.Y.Z.apk (el archivo local no se renombra).
NOMBRE="$(basename "$APK")"
case "$NOMBRE" in arviko-prueba-*.apk) NOMBRE="ARVIKO-Shop-${NOMBRE#arviko-prueba-}";; esac
MB=$(( $(stat -c %s "$APK") / 1048576 ))
[ "$MB" -lt 50 ] || { echo "El APK pesa $MB MB y el bot solo admite hasta 50 MB." >&2; exit 1; }
echo "Enviando $(basename "$APK") ($MB MB). Con conexión lenta puede tardar varios minutos…"
# Hasta 30 min: la subida es lo lento. Se muestra el resultado de Telegram (nunca el token).
RES="$(curl -s --max-time 1800 -w '\n%{http_code}' -K <(url sendDocument) \
  --form-string "chat_id=$(cat "$CHAT_F")" --form-string "caption=$TEXTO
SHA-256: $SHA" -F "document=@$APK;filename=$NOMBRE" || echo -e '\n000')"
CODIGO="$(echo "$RES" | tail -1)"
if [ "$CODIGO" = "200" ]; then echo "APK enviado a tu Telegram."
else
  echo "No se pudo enviar (código $CODIGO: $(echo "$RES" | head -1 | python3 -I -c 'import json,sys
try: print(json.load(sys.stdin).get("description",""))
except Exception: print("sin respuesta: se cortó la conexión o tardó demasiado")'))." >&2; exit 1
fi
