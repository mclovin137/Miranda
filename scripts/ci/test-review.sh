#!/usr/bin/env bash
# test-review (Java/Maven): testes com cobertura mínima aplicada pelo JaCoCo no pom (check com regra de cobertura).
set -euo pipefail
command -v mvn >/dev/null || { echo "mvn ausente" >&2; exit 1; }
grep -q 'jacoco-maven-plugin' pom.xml || { echo "pom.xml sem jacoco-maven-plugin (regra de cobertura mínima)" >&2; exit 1; }
mvn -B -ntp -C verify

# Painel: componentes, Worker e build de produção.
command -v npm >/dev/null || { echo "npm ausente" >&2; exit 1; }
cd painel
npm ci --no-audit --no-fund
npm test
npm run build
