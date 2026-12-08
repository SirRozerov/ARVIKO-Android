#!/usr/bin/env bash
# Manda un mensaje de texto (sin archivos) a tu chat con el bot. El token y el chat id se leen de
# ~/.config/arviko/bot.token y bot.chat; no se muestran.
# Uso: ./scripts/avisar-bot.sh "Texto"
set -euo pipefail
CONF="$HOME/.config/arviko"
TOKEN="$(cat "$CONF/bot.token")"; CHAT="$(cat "$CONF/bot.chat")"
# El token nunca va en la línea de órdenes de curl (se vería con «ps»): la URL entra por un descriptor.
curl -s --max-time 30 -o /dev/null -w '%{http_code}\n' -K <(printf 'url = "https://api.telegram.org/bot%s/sendMessage"\n' "$TOKEN") \
  --form-string "chat_id=$CHAT" --form-string "text=${1:?Indica el texto}" --form-string "disable_web_page_preview=false"
