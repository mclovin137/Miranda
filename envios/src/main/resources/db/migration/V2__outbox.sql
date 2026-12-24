-- Etapa 2: cada fato gravado também entra aqui, na mesma transação, até ser publicado no Kafka.
create table outbox (
    sequencia      bigint generated always as identity primary key,
    id             uuid         not null unique,     -- evento_id
    aggregatetype  varchar(40)  not null default 'envio',
    aggregateid    varchar(40)  not null,            -- chave da mensagem: ordem por envio
    type           varchar(80)  not null,
    source         varchar(80)  not null,
    ocorrido_em    timestamptz  not null,
    esquema        varchar(80)  not null,
    traceparent    varchar(55),
    payload        jsonb        not null,
    versao         bigint       not null,
    tardio         boolean      not null,
    status         varchar(20)  not null,
    tentativas     int          not null,
    criado_em      timestamptz  not null default now(),
    publicado_em   timestamptz
);
create index outbox_pendente on outbox (sequencia) where publicado_em is null;

insert into outbox (id, aggregateid, type, source, ocorrido_em, esquema, traceparent, payload, versao, tardio, status, tentativas)
select evento_id, envio_id, tipo, origem, ocorrido_em, 'urn:miranda:evento-envio:v' || esquema_versao, traceparent, payload,
       versao, tardio, status, tentativas
from envio_evento order by posicao;
