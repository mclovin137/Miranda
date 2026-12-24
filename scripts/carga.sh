#!/usr/bin/env bash
# Pico de fim de tarde com o sistema completo em processos locais. Uso: scripts/carga.sh [eventos por minuto] [minutos]
exec "$(dirname "$0")/fluxo.sh" miranda.fluxo.Carga "$@"
