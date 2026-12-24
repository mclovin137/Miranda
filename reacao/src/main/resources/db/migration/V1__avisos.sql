create table inbox (
    consumidor   varchar(40) not null,
    evento_id    uuid        not null,
    recebido_em  timestamptz not null default now(),
    primary key (consumidor, evento_id)
);

create table aviso (
    id             bigint generated always as identity primary key,
    evento_id      uuid        not null,
    canal          varchar(20) not null,
    envio_id       varchar(40) not null,
    tipo           varchar(80) not null,
    situacao       varchar(10) not null default 'PENDENTE'
                   check (situacao in ('PENDENTE', 'ENVIANDO', 'ENVIADO', 'REVISAO')),
    tentativas     int         not null default 0,
    disponivel_em  timestamptz not null default now(),
    atualizado_em  timestamptz not null default now(),
    motivo         varchar(200),
    unique (evento_id, canal)
);
create index aviso_pendente on aviso (disponivel_em, id) where situacao = 'PENDENTE';
create index aviso_enviando on aviso (atualizado_em) where situacao = 'ENVIANDO';
create index aviso_do_envio on aviso (envio_id, id);

-- Caixa de saída do canal simulado. Não tem unicidade de propósito: um envio duplicado aparece aqui.
create table mensagem_simulada (
    id          bigint generated always as identity primary key,
    aviso_id    bigint       not null,
    envio_id    varchar(40)  not null,
    texto       varchar(300) not null,
    enviada_em  timestamptz  not null default now()
);

create table evento_ilegivel (
    id           bigint generated always as identity primary key,
    chave        text,
    cabecalhos   text        not null,
    corpo        text,
    recebido_em  timestamptz not null default now()
);
