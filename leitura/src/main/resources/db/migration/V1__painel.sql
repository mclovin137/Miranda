-- Projeção do painel: pode ser apagada e refeita a partir do histórico de envios. Não guarda dados pessoais.
create table painel_envio (
    envio_id          varchar(40) primary key,
    transportadora    varchar(60),
    cidade_destino    varchar(80),
    status            varchar(20) not null,
    tentativas        int         not null,
    ultimo_evento_em  timestamptz,               -- último fato da transportadora que mudou o estado
    versao            bigint      not null
);
create index painel_cidade on painel_envio (lower(cidade_destino) text_pattern_ops, envio_id);
create index painel_status on painel_envio (status, envio_id);

create table linha_do_tempo (
    envio_id     varchar(40) not null,
    versao       bigint      not null,
    tipo         varchar(80) not null,
    ocorrido_em  timestamptz not null,
    tardio       boolean     not null,
    status       varchar(20) not null,
    dados        jsonb       not null,
    primary key (envio_id, versao)
);

-- Mensagem que nenhuma nova tentativa resolveria. Guardar aqui evita travar a partição sem perder o original.
create table evento_ilegivel (
    topico       varchar(200) not null,
    particao     int          not null,
    posicao      bigint       not null,
    chave        text,
    cabecalhos   text         not null,
    corpo        text,
    erro         varchar(500) not null,
    recebido_em  timestamptz  not null default now(),
    primary key (topico, particao, posicao)
);
