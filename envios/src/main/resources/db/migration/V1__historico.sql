-- Etapa 1: recepção e histórico. A outbox entra na etapa 2.

create table evento_bruto (
    id               bigint generated always as identity primary key,
    transportadora   varchar(60)  not null,
    corpo            bytea        not null,   -- bytes exatos que foram assinados
    assinatura       varchar(128) not null,
    assinado_em      timestamptz  not null,
    recebido_em      timestamptz  not null default now(),
    situacao         varchar(12)  not null default 'PENDENTE'
                     check (situacao in ('PENDENTE', 'APLICADO', 'REPETIDO', 'REVISAO')),
    processado_em    timestamptz,
    traceparent      varchar(55),
    check ((situacao = 'PENDENTE') = (processado_em is null))
);
create index evento_bruto_pendente on evento_bruto (id) where situacao = 'PENDENTE';

create table destinatario (
    id        uuid primary key,
    nome      varchar(120) not null,
    contato   varchar(160) not null,
    cpf_hmac  bytea        not null check (octet_length(cpf_hmac) = 32)  -- HMAC com chave fora do banco
);
create index destinatario_cpf on destinatario (cpf_hmac);

create table envio (
    id               varchar(40) primary key,
    transportadora   varchar(60) not null,
    cidade_destino   varchar(80) not null,
    destinatario_id  uuid references destinatario on delete set null,  -- excluir a pessoa não toca o histórico
    versao           bigint      not null default 0,
    criado_em        timestamptz not null default now()
);

create table envio_evento (
    envio_id        varchar(40) not null references envio,
    versao          bigint      not null check (versao > 0),
    evento_id       uuid        not null unique,
    tipo            varchar(80) not null,
    esquema_versao  smallint    not null,
    payload         jsonb       not null,
    tardio          boolean     not null,
    ocorrido_em     timestamptz not null,
    gravado_em      timestamptz not null default now(),
    evento_bruto_id bigint      references evento_bruto on delete set null,
    primary key (envio_id, versao)
);

create table evento_revisao (
    id               bigint generated always as identity primary key,
    evento_bruto_id  bigint       not null unique references evento_bruto,
    motivo           varchar(40)  not null check (motivo in ('ENVIO_DESCONHECIDO', 'CODIGO_DESCONHECIDO', 'FORMATO_INVALIDO')),
    detalhe          varchar(500),
    criado_em        timestamptz  not null default now(),
    resolvido_em     timestamptz
);

-- O histórico só cresce: alterar um fato é sempre erro. A única exceção é soltar a referência ao evento
-- bruto, que tem retenção própria. DELETE fica livre para a limpeza dos envios de demonstração.
create function envio_evento_imutavel() returns trigger language plpgsql as $$
begin
    if new.evento_bruto_id is null
       and (to_jsonb(new) - 'evento_bruto_id') = (to_jsonb(old) - 'evento_bruto_id') then
        return new;
    end if;
    raise exception 'envio_evento é imutável (envio %, versão %)', old.envio_id, old.versao;
end $$;
create trigger envio_evento_imutavel before update on envio_evento
    for each row execute function envio_evento_imutavel();
