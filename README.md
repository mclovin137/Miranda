# Miranda

Plataforma de rastreamento de entregas orientada a eventos: recebe fatos das transportadoras, guarda o histórico de cada envio e reage a ele. Projeto do Caderno de Ciência da Computação.

O histórico no PostgreSQL é a fonte da verdade; o Kafka só distribui. O andamento está em [docs/roadmap.md](docs/roadmap.md).

| Pasta | O que tem |
|---|---|
| `contratos/` | Eventos, regra de estado, id do evento, assinatura do webhook e JSON Schema |
| `simulador/` | Lotes de webhooks com semente fixa: repetidos, atrasados e fora de ordem |
| `envios/` | Migração do histórico (a aplicação ainda não existe) |
| `scripts/base/` | Provas que rodam sem Maven nem Docker |

Rodar as provas (Java 21, PostgreSQL 16 instalado, Python com `jsonschema`): `scripts/base/verificar-base.sh`

`pom.xml` e `src/` são o esqueleto do template do Puck e saem quando os módulos Maven entrarem.
