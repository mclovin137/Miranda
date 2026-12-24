#!/usr/bin/env bash
# Pico de fim de tarde com o sistema completo em processos locais. Uso: scripts/carga.sh [eventos por minuto] [minutos]
set -euo pipefail
cd "$(dirname "$0")/.."
mvn -B -ntp -q -DskipTests -Djacoco.skip package
cd ponta-a-ponta
mvn -B -ntp -q dependency:build-classpath -Dmdep.outputFile=target/classpath.txt -Dmdep.includeScope=test >/dev/null 2>&1 || {
  # As dependências internas só são achadas pelo reator.
  (cd .. && mvn -B -ntp -q -DskipTests -Djacoco.skip package dependency:build-classpath -Dmdep.outputFile=target/classpath.txt -Dmdep.includeScope=test)
}
java -cp "target/test-classes:$(cat target/classpath.txt)" miranda.fluxo.Carga "$@" 2>&1 | grep RESULTADO
