# ADR 003: consulta periódica por padrão, Debezium como opção

**Situação:** proposta (24/12/2026).

`MIRANDA_OUTBOX_MODO=debezium` desliga a consulta, e o módulo `conector` publica as mesmas mensagens pelo log do PostgreSQL. Os dois modos passam no mesmo tipo de teste, com Kafka e publicador mortos no meio da carga.

A versão hospedada fica com a consulta: a latência já cumpre a meta com folga, e o Connect custa mais um processo.

O Debezium 3.6 não funciona com o Kafka Connect 4.4, que removeu uma classe usada por ele. Por isso o `conector` fixa Connect 4.3, e o broker do compose também é 4.3. Suba os dois juntos.
