# Medição de carga

`scripts/carga.sh 3000 4`, em 24/12/2026, num contêiner de 2 núcleos e 7 GB que rodava também o gerador, o PostgreSQL e o Kafka. **Não é a medição do notebook** pedida na etapa 7.

| Medida | p50 | p95 | p99 | Máximo | Meta |
|---|---|---|---|---|---|
| Resposta do webhook | 2,2 ms | 7,9 ms | 13,5 ms | 51,7 ms | abaixo de 100 ms |
| Da gravação do evento bruto até o painel | 210 ms | 350 ms | 388 ms | 437 ms | p95 abaixo de 2 s |

12.000 chamadas a 3.000 por minuto, sem erro; 11.256 fatos medidos. O atraso é formado sobretudo pelas duas consultas periódicas de 200 ms (evento bruto e outbox).

Memória na demonstração, com 256 MB de heap por aplicação: `envios` 264 MB, `leitura` 265 MB, `reacao` 308 MB, Kafka 380 MB e PostgreSQL até 405 MB. Cerca de 1,6 GB, contra 5 GB estimados.

Memória do compose em Arm, medida pela CI (`imagens`, 24/12/2026), logo após a partida: `envios` 292 MiB, `leitura` 287 MiB, `reacao` 317 MiB, simulador 86 MiB, Kafka 347 MiB e PostgreSQL 77 MiB. Total de 1,4 GiB, sem o Caddy.
