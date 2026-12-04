#!/usr/bin/env bash
# Muestra lo que extrae el motor de unos textos de ejemplo (usa la compilación de build-local).
set -euo pipefail
RAIZ="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
export JAVA_HOME="${JAVA_HOME:-$HOME/.local/opt/jdk-17.0.21.1+2}"
KOTLIN_HOME="${KOTLIN_HOME:-$HOME/.local/opt/kotlinc-2.4.21/kotlinc}"
[ -d "$RAIZ/build-local/main" ] || "$KOTLIN_HOME/bin/kotlinc" -J-Xmx1g $(find "$RAIZ/motor/src/main" -name '*.kt') -d "$RAIZ/build-local/main"
mkdir -p "$RAIZ/build-local/demo"
"$KOTLIN_HOME/bin/kotlinc" -J-Xmx1g -cp "$RAIZ/build-local/main" "$RAIZ/scripts/Demo.kt" -d "$RAIZ/build-local/demo" 2>/dev/null
"$JAVA_HOME/bin/java" -cp "$RAIZ/build-local/main:$RAIZ/build-local/demo:$KOTLIN_HOME/lib/kotlin-stdlib.jar" DemoKt "$@"
