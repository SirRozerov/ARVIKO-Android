#!/usr/bin/env bash
# Sube una versión al repositorio PRIVADO de GitHub en un solo paso (lo ejecuta la persona dueña
# del repositorio, con su sesión de `gh`). No muestra tokens.
#
# Uso: ./scripts/subir-version.sh 0.9.3 ["Notas de la versión"]
set -euo pipefail
RAIZ="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
VERSION="${1:?Indica la versión, p. ej. 0.9.3}"
NOTAS="${2:-ARVIKO $VERSION (versión de prueba).}"
REPO="SirRozerov/ARVIKO-Android"
COPIA="${COPIA:-$HOME/Proyectos/ARVIKO-github}"
APK="${APK:-$HOME/Descargas/ARVIKO/arviko-prueba-$VERSION.apk}"
GH="${GH:-$HOME/.local/bin/gh}"
command -v "$GH" >/dev/null 2>&1 || GH=gh

[ -f "$APK" ] || { echo "No encuentro el APK: $APK" >&2; exit 1; }
[ -d "$COPIA/.git" ] || { echo "No existe la copia limpia en $COPIA" >&2; exit 1; }

# Salvaguarda: nunca subir un APK que lleve la clave de Telegram (la versión local «con Telegram»).
HASH="$(awk -F= '/^telegram.api_hash=/{print $2}' "$RAIZ/local.properties" 2>/dev/null | tr -d ' \r')"
# Se cuenta en vez de usar «grep -q»: con pipefail, grep -q cortaría a unzip (SIGPIPE) y la comprobación fallaría en silencio.
if [ -n "$HASH" ] && [ "$(unzip -p "$APK" 2>/dev/null | grep -acF "$HASH" || true)" != "0" ]; then
  echo "Este APK contiene la clave de Telegram: NO se sube." >&2; exit 1
fi

echo "1/4 Comprobando que el repositorio sigue siendo privado…"
privado="$("$GH" repo view "$REPO" --json isPrivate --jq .isPrivate)"
[ "$privado" = "true" ] || { echo "El repositorio NO es privado: no subo nada." >&2; exit 1; }

echo "2/4 Poniendo al día la copia limpia…"
"$RAIZ/scripts/actualizar-copia-github.sh" "$VERSION" >/dev/null || true

echo "3/4 Subiendo el código…"
git -C "$COPIA" push

# El APK se publica con el nombre de la app: ARVIKO-Shop-beta-X.Y.Z.apk (sin espacios: GitHub los cambia).
PUBLICO="$(mktemp -d)/ARVIKO-Shop-beta-$VERSION.apk"; cp "$APK" "$PUBLICO"
echo "4/4 Publicando la versión v$VERSION-prueba con el APK…"
if "$GH" release view "v$VERSION-prueba" -R "$REPO" >/dev/null 2>&1; then
  echo "La versión v$VERSION-prueba ya existía: no la toco."
else
  (cd "$COPIA" && "$GH" release create "v$VERSION-prueba" "$PUBLICO" -R "$REPO" \
     --title "ARVIKO Shop beta $VERSION" --prerelease --notes "$NOTAS")
fi
echo "Listo: https://github.com/$REPO/releases/tag/v$VERSION-prueba"
