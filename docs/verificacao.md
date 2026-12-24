# Comandos de verificação

Evidências executadas pertencem à PR, com SHA e limitações. Pré-requisitos: Java 21, Maven 3.9 e Node 22. Docker só para as imagens.

| Comando, na raiz | O que comprova | Limite |
| --- | --- | --- |
| `mvn verify` | Tudo em Java, com PostgreSQL e Kafka reais em processo | Um broker |
| `mvn verify -Dit.test=FluxoIT` | Três aplicações em processos, com Kafka, `envios` e `leitura` mortos no meio da carga; projeção refeita; um aviso por fato; alertas iguais ao SQL | Idem |
| `mvn verify -Dit.test=DebeziumIT` | A mesma publicação pelo Debezium | Idem |
| `mvn verify -Dit.test=PartidaIT` | `envios` sobe e recebe com o Kafka fora do ar, e publica quando ele volta | Idem |
| `mvn verify -Dit.test=TraceIT` | Um id de trace nas três aplicações | Coletor de teste, não o Jaeger |
| `cd painel && npm test && npm run build` | Telas, Worker e build | Sem navegador real |
| `scripts/ci/test-review.sh` | Os dois acima | Leva cerca de 5 minutos |
| `scripts/ci/code-review.sh` | Checkstyle | — |
| `scripts/ci/architecture-review.sh` | Nenhuma aplicação importa outra | Não vê acesso por HTTP |
| `scripts/ci/security-review.sh` | Vulnerabilidades em dependências | Exige `NVD_API_KEY` |
| `scripts/carga.sh 3000 10` | Tempo de resposta e atraso até o painel | Vale para a máquina em que roda |
| `infra/fumaca.sh` | O compose no ar, do cadastro ao aviso | Exige Docker |

`ci-rapida` roda em todo PR, inclusive os empilhados. `imagens` constrói em Arm, sobe o compose e confere que rota interna não sai pelo Caddy. `ci` completa roda na promoção para `main`.
