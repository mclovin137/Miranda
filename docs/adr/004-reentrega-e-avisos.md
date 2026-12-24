# ADR 004: prazos de reentrega e aviso incerto

**Situação:** proposta (24/12/2026). Os prazos são escolhas de implementação.

- Ocorrência com tentativa abre prazo de 24 horas para nova saída; pedido de devolução abre prazo de 72 horas. Prazo vencido vai para `/interno/reentregas/vencidas`. A Miranda não manda comando à transportadora, porque a especificação não define um.
- O prazo conta da chegada do fato, não do instante dele: um lote atrasado não pode nascer vencido.
- Fato tardio não gera aviso. "Saiu para entrega" depois da entrega só confundiria.
- Aviso só é repetido quando o canal garante que nada saiu. Qualquer outra dúvida vai para revisão.
