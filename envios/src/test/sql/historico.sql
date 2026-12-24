-- Provas do esquema V1 em PostgreSQL real. Qualquer divergência aborta (ON_ERROR_STOP).
begin;
insert into destinatario values ('00000000-0000-0000-0000-000000000001', 'Pessoa Ficticia', 'p@example.com', sha256('x'));
insert into envio (id, transportadora, cidade_destino, destinatario_id)
values ('E1', 'veloz', 'Goiania', '00000000-0000-0000-0000-000000000001');

-- O mesmo lote de três fatos enviado 100 vezes gera um único histórico.
do $$
declare v bigint; n int;
begin
    for rodada in 1..100 loop
        for fato in 1..3 loop
            select versao into v from envio where id = 'E1' for update;
            insert into envio_evento (envio_id, versao, evento_id, tipo, esquema_versao, payload, tardio, ocorrido_em)
            values ('E1', v + 1, md5('fato' || fato)::uuid, 'miranda.envio.EmTransito', 1, '{}', false, now())
            on conflict (evento_id) do nothing;
            get diagnostics n = row_count;
            update envio set versao = versao + n where id = 'E1';
        end loop;
    end loop;
    if (select count(*) from envio_evento) <> 3 or (select versao from envio) <> 3 then
        raise exception 'lote repetido alterou o histórico';
    end if;
end $$;

-- Cada comando abaixo precisa ser recusado com o código indicado.
create function pg_temp.recusa(comando text, codigo text) returns void language plpgsql as $$
begin
    begin
        execute comando;
    exception when others then
        if sqlstate = codigo then return; end if;
        raise exception 'esperado %, veio % (%): %', codigo, sqlstate, sqlerrm, comando;
    end;
    raise exception 'deveria recusar: %', comando;
end $$;
select pg_temp.recusa($q$insert into envio_evento values ('E1', 3, gen_random_uuid(), 't', 1, '{}', false, now())$q$, '23505');
select pg_temp.recusa($q$insert into envio_evento values ('NAO', 1, gen_random_uuid(), 't', 1, '{}', false, now())$q$, '23503');
select pg_temp.recusa($q$update envio_evento set tipo = 'outro'$q$, 'P0001');
select pg_temp.recusa($q$insert into evento_bruto (transportadora, corpo, assinatura, assinado_em, situacao) values ('v', '', 'x', now(), 'APLICADO')$q$, '23514');

-- Apagar os dados pessoais preserva os fatos.
delete from destinatario;
do $$ begin
    if (select count(*) from envio_evento) <> 3 or (select destinatario_id from envio) is not null then
        raise exception 'exclusão do destinatário afetou o histórico';
    end if;
end $$;

-- A limpeza do evento bruto solta a referência sem mudar o fato.
insert into evento_bruto (transportadora, corpo, assinatura, assinado_em) values ('v', '', 'x', now());
insert into envio_evento select 'E1', 4, gen_random_uuid(), 't', 1, '{}', false, now(), now(), max(id) from evento_bruto;
delete from evento_bruto;
rollback;
\echo historico ok
