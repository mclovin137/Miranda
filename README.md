# Miranda

Plataforma de rastreamento de entregas orientada a eventos: recebe fatos das transportadoras, guarda o histórico de cada envio e reage a ele. Projeto do Caderno de Ciência da Computação.

O histórico no PostgreSQL é a fonte da verdade; o Kafka só distribui. Se o Kafka cair, a recepção continua.

```text
transportadora ─ webhook HMAC ─► envios ─ outbox ─► Kafka ─┬─► leitura ─► painel
                                  │ histórico              └─► reacao ─► avisos e alertas de prazo
                                  └─ prazos de reentrega
```

## Rodar no computador

Precisa de Java 21, Maven e Node 22. Não precisa de Docker.

```bash
scripts/demo.sh                          # sistema completo e simulador
cd painel && npm ci && npm start         # http://localhost:4200
```

## Pastas

| Pasta | O que tem |
|---|---|
| `contratos/` | Eventos, regra de estado, assinatura e JSON Schema |
| `envios/` | Webhook, histórico, outbox e reentrega |
| `leitura/` | Projeção, API de consulta e reconstrução |
| `reacao/` | Avisos e monitor de prazo |
| `painel/` | Angular e Worker da Cloudflare |
| `simulador/` | Lotes com semente fixa: repetidos, atrasados e fora de ordem |
| `conector/` | Kafka Connect com Debezium, opcional |
| `ponta-a-ponta/` | Testes com processos reais e quedas |
| `infra/` | Docker Compose, Caddy, deploy e backup |

[Roadmap](docs/roadmap.md) · [Pendências](docs/pendencias.md) · [Regras](docs/rules.md) · [Verificação](docs/verificacao.md) · [Carga](docs/carga.md) · [Decisões](docs/adr)
