create table alerta_prazo (
    envio_id   varchar(40) not null,
    status     varchar(20) not null,
    desde      timestamptz not null,       -- instante do último fato, não o da chegada
    criado_em  timestamptz not null default now(),
    primary key (envio_id, status, desde)  -- um alerta por etapa parada, mesmo com mensagem repetida
);
