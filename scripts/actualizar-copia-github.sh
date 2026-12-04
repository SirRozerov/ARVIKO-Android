#!/usr/bin/env bash
# Actualiza la copia pública que se sube al repositorio PÚBLICO de GitHub (SirRozerov/ARVIKO-Android)
# con lo último confirmado en Git de este proyecto, y crea un commit en esa copia.
# No sube nada: al final muestra las dos órdenes para subir el código y publicar el APK.
#
# Uso: ./scripts/actualizar-copia-github.sh 0.6        (versión, para el mensaje y el APK)
set -euo pipefail
RAIZ="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
VERSION="${1:?Indica la versión, p. ej. 0.6}"
COPIA="$HOME/Proyectos/ARVIKO-publico"
[ -d "$COPIA/.git" ] || { echo "No existe la copia en $COPIA (créala con preparar-publicacion.sh)." >&2; exit 1; }
TMP="$(mktemp -d)"; trap 'rm -rf "$TMP"' EXIT
"$RAIZ/scripts/preparar-publicacion.sh" "$TMP/nueva" >/dev/null
# Sustituye el contenido de la copia (menos .git) por la versión limpia nueva.
find "$COPIA" -mindepth 1 -maxdepth 1 ! -name .git -exec rm -rf {} +
cp -a "$TMP/nueva/." "$COPIA/"
cd "$COPIA"
git add -A
if git diff --cached --quiet; then echo "Sin cambios respecto a la copia anterior."; exit 0; fi
git -c user.name=SirRozerov -c user.email=244312636+SirRozerov@users.noreply.github.com commit -q -m "ARVIKO Shop $VERSION"
echo "Commit creado en $COPIA (para subirlo: scripts/subir-version.sh $VERSION)."
