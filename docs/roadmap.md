# Roadmap

Cada versão é uma etapa da especificação "Miranda: arquitetura e roadmap". `implementada` quer dizer pronta num PR, com o teste indicado; vira `concluída` no merge em `dev`. O que depende do dono está em [pendencias.md](pendencias.md).

| Versão | Etapa | Critério de pronto | Prova | Status |
|---|---|---|---|---|
| v0.1.0 | 0. Fundação e deploy | Um commit chega à URL pública sozinho; memória medida | `imagens.yml` prova o compose; falta a VM | **parcial: depende das contas do dono** |
| v0.2.0 | 1. Histórico | O mesmo lote enviado 100 vezes gera um único histórico | `HistoricoTest` | implementada |
| v0.3.0 | 2. Publicação | Derrubar o Kafka no meio da carga não perde nem duplica | `FluxoIT` | implementada |
| v0.4.0 | 3. Painel | A projeção apagada volta idêntica, sem enviar aviso | `FluxoIT`, `LeituraTest` e testes do painel | implementada |
| v0.5.0 | 4. Avisos (MVP) | Evento repetido gera um aviso só; fluxo inteiro na URL pública | `AvisosTest`, `FluxoIT` | implementada, **falta a URL pública** |
| v0.6.0 | 5. Prazo | Alertas batem com o SQL, inclusive com atrasados | `MonitorDePrazoTest`, `FluxoIT` | implementada |
| v0.7.0 | 6. Reentrega | Reiniciar no meio não perde prazo | `ReentregaTest` | implementada |
| v0.8.0 | 7. Operação | Pico com p95 abaixo de 2 s no notebook, com relatório | `TraceIT`, `DebeziumIT`, [carga.md](carga.md) | implementada, **falta medir no notebook** |
| depois | 8. Extensões | Cada uma com o próprio PRD | — | não iniciada |

As tasks de cada etapa e as evidências ficam nos PRs.
