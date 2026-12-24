#!/usr/bin/env bash
# Backup diário dos bancos, enviado para fora da VM. Agende no cron. Uso: DESTINO=remoto:pasta infra/backup.sh
# DESTINO é um remoto do rclone (por exemplo, um bucket). Leitura fica de fora porque pode ser reconstruída.
set -euo pipefail
cd "$(dirname "$0")"
: "${DESTINO:?defina o remoto do rclone; backup que fica só na VM se perde com ela}"
command -v rclone >/dev/null || { echo "rclone ausente" >&2; exit 1; }
pasta=$(mktemp -d); trap 'rm -rf "$pasta"' EXIT
for banco in envios reacao; do
  docker compose exec -T postgres pg_dump -U postgres -Fc "$banco" >"$pasta/$banco-$(date +%F).dump"
  test -s "$pasta/$banco-$(date +%F).dump"
done
rclone copy "$pasta" "$DESTINO"
rclone delete --min-age 14d "$DESTINO"
echo "backup enviado para $DESTINO"
