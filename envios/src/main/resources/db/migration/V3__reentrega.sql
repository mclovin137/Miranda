-- Etapa 6: prazos de reentrega e devolução. As tentativas são contadas no envio, não aqui.
create table saga_reentrega (
    envio_id       varchar(40) primary key references envio on delete cascade,
    etapa          varchar(30) not null check (etapa in ('AGUARDANDO_TENTATIVA', 'TENTATIVA_EM_CURSO', 'AGUARDANDO_DEVOLUCAO', 'CONCLUIDA')),
    prazo          timestamptz,
    escalada_em    timestamptz,       -- o prazo venceu e o atendimento precisa agir
    atualizada_em  timestamptz not null default now(),
    check ((prazo is not null) = (etapa in ('AGUARDANDO_TENTATIVA', 'AGUARDANDO_DEVOLUCAO')))
);
create index saga_vencendo on saga_reentrega (prazo) where escalada_em is null;
