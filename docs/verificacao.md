# Comandos de verificação

Evidências executadas pertencem à PR, com SHA e limitações.

| Comando, na raiz | O que comprova | Limite |
| --- | --- | --- |
| `scripts/base/verificar-base.sh` | Tudo abaixo, mais compilação sem avisos e provas de estado, id, assinatura e simulador | Sem Spring, HTTP ou Kafka |
| `scripts/base/verificar-contratos.py` | Exemplos válidos e inválidos; compatibilidade com o esquema publicado | Não compara com o que o Java serializa |
| `scripts/base/verificar-banco.sh` | Migração em PostgreSQL real; lote repetido 100 vezes; histórico imutável | Sessão única: não prova concorrência |
| `scripts/ci/test-review.sh` | Build Maven e cobertura | Hoje só cobre o esqueleto do template |
| `gitleaks dir --redact .` | Segredos no diretório | Não substitui a guarda antes do push |

A CI rápida (`ci-rapida.yml`) ainda não chama `scripts/base/`. `scripts/ci/architecture-review.sh` falha de propósito até as fronteiras dos módulos serem declaradas.
