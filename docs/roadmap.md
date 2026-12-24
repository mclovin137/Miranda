# Roadmap

Cada versão é uma etapa da especificação "Miranda: arquitetura e roadmap". Task concluída = merge em `dev` com a CI rápida verde; por isso nada está concluído ainda. O MVP fecha na v0.5.0.

## v0.1.0 — Fundação e deploy (etapa 0) · status: em andamento

- **Aceite:** um commit chega à URL pública sozinho; a memória do conjunto foi medida.
- **Riscos:** CI, operação.

| # | Task | Dependência | Critério de conclusão e testes | Status |
|---|---|---|---|---|
| 1 | Repositório com template do Puck | — | `gate-rapida` verde | pronta localmente |
| 2 | JSON Schema e compatibilidade | 1 | `verificar-contratos.py` | pronta localmente |
| 3 | Simulador com semente fixa | 1 | Mesma semente, mesma saída; repetidos, atrasados e trocados | pronta localmente |
| 4 | Módulos Maven `contratos`, `simulador`, `envios`, `leitura`, `reacao` | 1 | `mvn verify`; provas da base em JUnit; fronteiras na CI | pendente |
| 5 | Docker Compose com Kafka e PostgreSQL, com limite de memória | 4 | As três aplicações sobem saudáveis | pendente |
| 6 | Imagens Arm na CI | 4 | Imagem publicada a partir da `dev` | pendente |
| 7 | Deploy na VM e no Worker | 5, 6 e contas do dono | Commit chega à URL; memória medida com o Ariel ligado | pendente |

## v0.2.0 — Histórico (etapa 1) · status: planejado

- **Aceite:** o mesmo lote enviado 100 vezes gera um único histórico; 202 em menos de 100 ms, só depois de gravar.
- **Riscos:** entrada não confiável, dados.

| # | Task | Dependência | Critério de conclusão e testes | Status |
|---|---|---|---|---|
| 1 | Esquema do histórico | — | `verificar-banco.sh` | pronta localmente |
| 2 | Webhook com HMAC, janela e limite de corpo | 1 | Recusa assinatura errada, antiga e corpo grande | pendente |
| 3 | Tradutores Veloz e Rota Sul | — | Todo código vira evento válido no esquema; desconhecido vai para revisão | pendente |
| 4 | Processo que aplica evento bruto | 1, 3 | Dois processos ao mesmo tempo não duplicam nem perdem | pendente |

## v0.3.0 — Publicação (etapa 2) · status: planejado
Outbox lida por consulta, Kafka e projeção do painel. **Aceite:** derrubar o Kafka no meio da carga não perde nem duplica nada.

## v0.4.0 — Painel (etapa 3) · status: planejado
Tela Angular, busca e reconstrução. **Aceite:** a projeção apagada volta idêntica, sem enviar aviso.

## v0.5.0 — Avisos (etapa 4, fecha o MVP) · status: planejado
Notificador, repetição e revisão. **Aceite:** evento repetido gera um aviso só; o fluxo inteiro roda na URL pública.

## v0.6.0 — Prazo (etapa 5) · status: planejado
Monitor com Kafka Streams. **Aceite:** os alertas batem com a consulta SQL, inclusive com eventos atrasados.

## v0.7.0 — Reentrega (etapa 6) · status: planejado
Prazos, terceira falha e pedido de devolução. **Aceite:** reiniciar a aplicação no meio não perde prazo.

## v0.8.0 — Operação (etapa 7) · status: planejado
Traces, atraso das filas, carga e Debezium. **Aceite:** pico de fim de tarde com p95 abaixo de 2 segundos no notebook, com relatório.

## Depois — Extensões (etapa 8)
OpenSearch, classificação de texto livre pela Íris e eventos vindos do Ariel, cada uma com o próprio PRD.
