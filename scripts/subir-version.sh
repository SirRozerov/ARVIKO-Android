#!/usr/bin/env bash
# Publica una versión en el repositorio PÚBLICO de GitHub (SirRozerov/ARVIKO-Android) en un solo
# paso: pone al día la copia pública, sube el código y crea la release con el APK
# ARVIKO-Shop-beta-X.Y.Z.apk y su SHA-256 en las notas. Lo ejecuta la persona dueña del repositorio
# con su sesión de `gh`. No muestra tokens.
#
# Solo sube desde ~/Proyectos/ARVIKO-publico (un único historial limpio). Nunca desde la carpeta de
# trabajo ni desde la copia antigua ARVIKO-github (su historial no es publicable).
#
# Uso: ./scripts/subir-version.sh 0.17.7 ["Notas de la versión"]
set -euo pipefail
RAIZ="$(cd "$(dirname "$(readlink -f "${BASH_SOURCE[0]}")")/.." && pwd)"
VERSION="${1:?Indica la versión, p. ej. 0.17.7}"
NOTAS="${2:-ARVIKO Shop beta $VERSION.}"
REPO="SirRozerov/ARVIKO-Android"
COPIA="$HOME/Proyectos/ARVIKO-publico"
# Primer commit del historial público: si la copia no desciende de él, no es la copia limpia.
RAIZ_PUBLICA="e9d83eb"
APK="${APK:-$HOME/Descargas/ARVIKO/arviko-prueba-$VERSION.apk}"
GH="${GH:-$HOME/.local/bin/gh}"
command -v "$GH" >/dev/null 2>&1 || GH=gh

[ -f "$APK" ] || { echo "No encuentro el APK: $APK" >&2; exit 1; }
[ -d "$COPIA/.git" ] || { echo "No existe la copia pública en $COPIA" >&2; exit 1; }

echo "1/5 Revisando el APK (claves, token, rutas, correos)…"
"$RAIZ/scripts/revisar-apk-publico.sh" "$APK" || { echo "El APK no se puede publicar." >&2; exit 1; }

echo "2/5 Comprobando la copia pública…"
[ "$(git -C "$COPIA" rev-list --max-parents=0 HEAD | cut -c1-7)" = "$RAIZ_PUBLICA" ] || { echo "La copia no es el historial público limpio: no subo nada." >&2; exit 1; }
case "$(git -C "$COPIA" remote get-url origin)" in
  https://github.com/$REPO.git|git@github.com:$REPO.git) ;;
  *) echo "El remoto de la copia no es $REPO: no subo nada." >&2; exit 1 ;;
esac

echo "3/5 Poniendo al día la copia pública…"
"$RAIZ/scripts/actualizar-copia-github.sh" "$VERSION"

echo "4/5 Subiendo el código…"
git -C "$COPIA" push -u origin main

PUBLICO="$(mktemp -d)/ARVIKO-Shop-beta-$VERSION.apk"; cp "$APK" "$PUBLICO"
SHA="$(sha256sum "$PUBLICO" | cut -d' ' -f1)"
NOTAS_COMPLETAS="$NOTAS

**Descarga:** ARVIKO-Shop-beta-$VERSION.apk (Android 7+, 64 bits)
**SHA-256:** \`$SHA\`

ARVIKO Shop usa la API de Telegram, pero es una app independiente: no es de Telegram ni está afiliada ni respaldada por Telegram."
echo "5/5 Publicando la versión v$VERSION-prueba con el APK…"
if "$GH" release view "v$VERSION-prueba" -R "$REPO" >/dev/null 2>&1; then
  echo "La versión v$VERSION-prueba ya existía: no la toco."
else
  (cd "$COPIA" && "$GH" release create "v$VERSION-prueba" "$PUBLICO" -R "$REPO" \
     --title "ARVIKO Shop beta $VERSION" --prerelease --notes "$NOTAS_COMPLETAS")
fi
echo "Listo: https://github.com/$REPO/releases/tag/v$VERSION-prueba"
