-- Quando o fato chegou ao painel: mede o atraso de ponta a ponta. Muda numa reconstrução.
alter table linha_do_tempo add column projetado_em timestamptz not null default clock_timestamp();
