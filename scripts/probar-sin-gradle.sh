#!/usr/bin/env bash
# Compila y ejecuta las pruebas del módulo `motor` usando kotlinc + JUnit Console,
# sin Gradle. Útil con conexión lenta o sin caché de dependencias.
set -euo pipefail
RAIZ="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
export JAVA_HOME="${JAVA_HOME:-$HOME/.local/opt/jdk-17.0.21.1+2}"
KOTLIN_HOME="${KOTLIN_HOME:-$HOME/.local/opt/kotlinc-2.4.21/kotlinc}"
JUNIT_JAR="${JUNIT_JAR:-$HOME/.local/opt/arviko-descargas/junit-platform-console-standalone-6.1.3.jar}"
SALIDA="$RAIZ/build-local"
rm -rf "$SALIDA" && mkdir -p "$SALIDA"

"$KOTLIN_HOME/bin/kotlinc" -J-Xmx1g $(find "$RAIZ/motor/src/main" -name '*.kt') -d "$SALIDA/main"
"$KOTLIN_HOME/bin/kotlinc" -J-Xmx1g \
  -cp "$SALIDA/main:$KOTLIN_HOME/lib/kotlin-test.jar:$KOTLIN_HOME/lib/kotlin-test-junit5.jar:$JUNIT_JAR" \
  $(find "$RAIZ/motor/src/test" -name '*.kt') -d "$SALIDA/test"

"$JAVA_HOME/bin/java" -Xmx512m -jar "$JUNIT_JAR" execute \
  --class-path "$SALIDA/main:$SALIDA/test:$RAIZ/motor/src/test/resources:$KOTLIN_HOME/lib/kotlin-stdlib.jar:$KOTLIN_HOME/lib/kotlin-test.jar:$KOTLIN_HOME/lib/kotlin-test-junit5.jar" \
  --scan-class-path "$SALIDA/test" --disable-banner --details=tree "$@"
