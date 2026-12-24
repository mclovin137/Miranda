#!/usr/bin/env bash
# Provas da base: Java 21 sem dependências, contratos e banco.
set -euo pipefail
cd "$(dirname "$0")/../.."
classes=$(mktemp -d); trap 'rm -rf "$classes"' EXIT
find contratos simulador verificacao -name '*.java' -print0 | xargs -0 javac --release 21 -Xlint:all -Werror -d "$classes"
java -cp "$classes" miranda.verificacao.VerificarBase
python3 scripts/base/verificar-contratos.py
scripts/base/verificar-banco.sh
