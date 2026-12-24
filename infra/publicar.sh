#!/usr/bin/env bash
# Atualiza a VM para uma versão das imagens. Uso, dentro da VM: infra/publicar.sh <versão>. Voltar é publicar a anterior.
set -euo pipefail
cd "$(dirname "$0")"
versao=${1:?informe a versão (sha do commit)}
[[ $versao =~ ^[0-9a-f]{40}$ ]] || { echo "versão inválida" >&2; exit 2; }
test -f .env || { echo "crie infra/.env a partir de .env.exemplo" >&2; exit 1; }
sed -i "s/^MIRANDA_VERSAO=.*/MIRANDA_VERSAO=$versao/" .env
docker compose pull -q envios leitura reacao simulador
docker compose up -d --remove-orphans --wait
./fumaca.sh
docker stats --no-stream --format 'table {{.Name}}\t{{.MemUsage}}'
docker image prune -f >/dev/null
