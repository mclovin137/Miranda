# Bibliotecas e ferramentas da Miranda

Os manifests são a fonte de versão: `pom.xml` (e o pai do Spring Boot), `conector/pom.xml` e `painel/package-lock.json`.

## Runtime

| Componente | Versão/fonte | Finalidade | Estado |
| --- | --- | --- | --- |
| Spring Boot | `4.2.0` em `pom.xml` | Web, JDBC, Flyway, Kafka, Actuator e OpenTelemetry | Em uso |
| Kafka (clientes e Streams) | `4.4.0`, pelo Spring Boot | Publicação, consumo e monitor de prazo | Em uso |
| Jackson | 3, pelo Spring Boot | JSON dos contratos | Em uso |
| Micrometer Prometheus | pelo Spring Boot | Métricas | Em uso |
| Debezium PostgreSQL | `3.6.0.Final` em `conector/pom.xml` | Publicação alternativa da outbox | Opcional |
| Kafka Connect | `4.3.0` em `conector/pom.xml` | Executa o Debezium ([ADR 003](adr/003-debezium.md)) | Opcional |
| Angular | `22` em `painel/package.json` | Painel | Em uso |
| PostgreSQL | 16 no compose; 18 ou 19 nos testes | Um banco por aplicação | Em uso |

## Ferramentas de desenvolvimento e CI

| Ferramenta | Versão/fonte | Finalidade | Estado |
| --- | --- | --- | --- |
| `embedded-postgres` | `2.2.3` em `pom.xml` | PostgreSQL real nos testes, sem Docker | Em uso |
| `json-schema-validator` | `3.0.0` em `pom.xml` | Contratos | Em uso |
| JaCoCo | `0.8.16` em `pom.xml` | Cobertura mínima de 70% por classe | Em uso |
| Checkstyle | `13.0.0` em `pom.xml`, regras em `checkstyle.xml` | `code-review` | Em uso |
| OWASP Dependency-Check | `12.1.0` em `scripts/ci/security-review.sh` | `security-review` | Falta o secret `NVD_API_KEY` |
| Wrangler | `4` em `painel/package.json` | Worker do painel | Em uso |
| Vitest | `5` em `painel/package.json` | Testes do painel | Em uso |
| `lizard` (+ `pathspec`, `pygments`) | `1.26.1` por hash em `scripts/ci/requisitos-metricas.txt` | Métricas informativas | Só na CI completa |
