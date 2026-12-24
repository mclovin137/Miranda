# Bibliotecas e ferramentas da Miranda

Manifests são a fonte de versão. Kafka, Debezium e Angular ainda não são usados.

## Runtime

`contratos` e `simulador` usam só a biblioteca padrão do Java 21.

| Componente | Versão/fonte | Finalidade | Estado |
| --- | --- | --- | --- |
| Spring Boot | `4.0.10` em `pom.xml` | Esqueleto do template | A especificação pede a 4.2; trocar ao criar os módulos |
| PostgreSQL | 16 ou mais novo | Histórico | Esquema V1 provado |

## Ferramentas de desenvolvimento e CI

| Ferramenta | Versão/fonte | Finalidade | Estado |
| --- | --- | --- | --- |
| `jsonschema` (Python) | sem versão fixada | Validar contratos | Em uso local; fixar por hash ao entrar na CI |
| `lizard` (+ `pathspec`, `pygments`) | `1.26.1` por hash em `scripts/ci/requisitos-metricas.txt` | Métricas informativas | Só na CI completa |
