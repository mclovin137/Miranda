#!/usr/bin/env bash
# Compila e executa uma classe do módulo ponta-a-ponta. Uso interno de demo.sh e carga.sh.
set -euo pipefail
classe=$1; shift
cd "$(dirname "$0")/.."
mvn -B -ntp -q -DskipTests -Djacoco.skip package dependency:build-classpath -Dmdep.outputFile=target/classpath.txt -Dmdep.includeScope=test
cd ponta-a-ponta
fixas=false; [ "$classe" = miranda.fluxo.Demonstracao ] && fixas=true
java -Dmiranda.portas-fixas=$fixas -cp "target/test-classes:$(cat target/classpath.txt)" "$classe" "$@" 2>&1 \
  | grep --line-buffered -vE 'SLF4J|Picked up|DEBUG|INFO'
