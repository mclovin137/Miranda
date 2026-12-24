#!/usr/bin/env bash
# Prova o compose de ponta a ponta: envio cadastrado, webhook assinado, painel e aviso. Roda na rede interna.
set -euo pipefail
cd "$(dirname "$0")"
set -a; . ./.env; set +a
id="FUMACA-$(date +%s)"; agora=$(date +%s)
corpo="{\"id\":\"$id\",\"shipment\":\"$id\",\"status\":\"DELIVERED\",\"at\":\"$(date -u +%FT%TZ)\"}"
assinatura=$(printf '%s.%s' "$agora" "$corpo" | openssl dgst -sha256 -hmac "$MIRANDA_SEGREDO_VELOZ" | awk '{print $NF}')
chamar() { docker run --rm --network miranda_interna curlimages/curl:8.11.1 -sS --max-time 10 "$@"; }
chamar -f -o /dev/null -H "Authorization: Bearer $MIRANDA_TOKEN_INTERNO" -H 'Content-Type: application/json' \
  -d "{\"id\":\"$id\",\"transportadora\":\"veloz\",\"cidadeDestino\":\"Goiania\"}" http://envios:8080/envios
chamar -f -o /dev/null -H 'Content-Type: application/json' -H "X-Miranda-Instante: $agora" -H "X-Miranda-Assinatura: $assinatura" -d "$corpo" http://envios:8080/webhooks/veloz
for _ in $(seq 30); do
  painel=$(chamar "http://leitura:8080/api/envios/$id" || true); avisos=$(chamar "http://reacao:8080/api/avisos?envio=$id" || true)
  if [[ $painel == *'"status":"ENTREGUE"'* && $avisos == *'"situacao":"ENVIADO"'* ]]; then echo "fumaça ok: $id"; exit 0; fi
  sleep 2
done
echo "o envio $id não chegou ao painel ou ao aviso: $painel $avisos" >&2; exit 1
