#!/usr/bin/env bash
# Sobe PostgreSQL, Kafka e as três aplicações sem Docker e alimenta com o simulador. Os dados somem ao encerrar.
# Uso: scripts/demo.sh [envios] [pausa em ms entre eventos]
exec "$(dirname "$0")/fluxo.sh" miranda.fluxo.Demonstracao "$@"
