# O que falta e de quem depende

Tudo o que podia ser escrito e provado sem conta externa está feito. Atualizado em 24/12/2026.

## Depende do dono

| Item | O que fazer | Libera |
|---|---|---|
| Branch padrão | Settings > General: trocar `main` por `dev`. Em Rules, exigir `gate-rapida` na `dev` e `gate` na `main` | Fluxo do Puck |
| Merge dos PRs | Integrar nesta ordem: 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 16, 15 e 14. Apagar a branch a cada merge, para o GitHub apontar o PR seguinte para `dev`. Depois, `dev → main` | Tasks concluídas |
| Revisão humana e do Neo | Ler os pontos de segurança: webhook, token interno, dados pessoais, workflows | Promoção para `main` |
| ADR 001 a 005 | Aceitar ou mudar | — |
| Secret `NVD_API_KEY` | Chave gratuita em nvd.nist.gov/developers | `security-review` da CI completa, que falha sem ela |
| VM da Oracle | Criar a conta e a VM Arm, instalar Docker, abrir 80 e 443 | Deploy |
| DuckDNS | Criar o subdomínio e apontar para a VM | HTTPS da API |
| Cloudflare | Criar a conta e um token com permissão de Workers | Painel público |
| Ariel | Decidir quem fica no ar se só um couber | Medição conjunta |

### Ligar o deploy

1. Na VM: copiar `infra/`, criar `infra/.env` a partir de `.env.example` e ligar o Caddy (perfil `caddy`, ou o do Ariel com `infra/Caddyfile`).
2. No GitHub, criar o ambiente `producao` com os secrets `VM_CHAVE_SSH`, `VM_KNOWN_HOSTS`, `VM_USUARIO_E_HOST`, `CLOUDFLARE_API_TOKEN` e `CLOUDFLARE_ACCOUNT_ID`, e a variável `API_ORIGEM`.
3. Tornar públicos os quatro pacotes no GHCR depois da primeira publicação, ou fazer login na VM.
4. Criar a variável de repositório `DEPLOY_ATIVO` com valor `true`. Cada push na `main` passa a publicar.
5. Agendar `infra/backup.sh` no cron, com um remoto do rclone.

## Não executado

| Item | Motivo | Como executar |
|---|---|---|
| Critério "um commit chega à URL pública sozinho" | Sem VM nem conta na Cloudflare | Passos acima |
| Memória com o Ariel ligado | Depende da VM e do Ariel | `docker stats` na VM |
| Carga e p95 no notebook | A medição existente é de outra máquina | `scripts/carga.sh 3000 10` |
| Queda com três brokers | Os testes usam um broker, morto e reiniciado | Compose próprio no notebook, com réplicas 3 e `min.insync.replicas` 2 |
| Prometheus, Grafana e Jaeger no ar | Só rodam no notebook. A configuração foi validada, mas não executada. O trace único foi provado com um coletor de teste | `infra/observabilidade/compose.yml` |
| Backup e restauração | Precisa de destino externo | `infra/backup.sh`, e restaurar um dump num banco vazio |
| Canal real de aviso | Fora do MVP: o canal é simulado | Nova implementação de `ICanal` |

## Etapa 8

Cada extensão pede o próprio PRD, ainda não escrito:

- **OpenSearch:** não depende de ninguém, mas só roda no notebook.
- **Classificação de texto livre:** depende da Íris no ar com o perfil `classificacao`.
- **Eventos do Ariel:** depende do Ariel publicar eventos.
