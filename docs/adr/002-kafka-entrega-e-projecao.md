# ADR 002: o evento publicado leva o estado resultante

**Situação:** proposta (24/12/2026).

O evento no Kafka leva versão, estado, tentativas e a marca de tardio, além do fato. Assim a projeção, o monitor e o Notificador não repetem a regra de estado, e o resultado deles não depende da ordem nem de repetição: vale a maior versão.

Consequências:

- O cadastro do envio virou o fato `Registrado`, para a cidade e a transportadora chegarem à leitura sem consulta cruzada.
- Mudar a regra de estado não corrige eventos já gravados. Eles registram a decisão tomada na época.
- Na reconstrução, `leitura` pede o histórico para `envios` por HTTP interno, em vez de ler o banco da outra aplicação.
