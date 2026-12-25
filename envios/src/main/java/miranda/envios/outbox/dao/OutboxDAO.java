package miranda.envios.outbox.dao;

import java.time.Duration;
import java.util.List;
import java.util.UUID;
import miranda.contratos.Envio;
import miranda.contratos.EventoPublicado;
import miranda.envios.comum.Instantes;
import miranda.envios.outbox.dominio.Pendente;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class OutboxDAO {

    private static final long TRAVA = 0x4d_49_52_02L;

    private final JdbcClient jdbc;

    OutboxDAO(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Na transação que grava o fato. */
    public void gravar(EventoPublicado e) {
        jdbc.sql("""
                insert into outbox (id, aggregateid, type, source, ocorrido_em, esquema, traceparent, payload, versao, tardio, status, tentativas)
                values (?, ?, ?, ?, ?, ?, ?, ?::jsonb, ?, ?, ?, ?)""")
                .params(e.id(), e.envioId(), e.tipo(), e.origem(), Instantes.paraBanco(e.ocorridoEm()), EventoPublicado.ESQUEMA, e.traceparent(),
                        e.dados(), e.versao(), e.tardio(), e.status().name(), e.tentativas())
                .update();
    }

    /** Vazio também quando outra instância já está publicando: a trava vale até o fim da transação. */
    public List<Pendente> travarPendentes(int limite) {
        if (!jdbc.sql("select pg_try_advisory_xact_lock(?)").param(TRAVA).query(Boolean.class).single()) {
            return List.of();
        }
        return jdbc.sql("""
                select sequencia, id, aggregateid, type, source, ocorrido_em, traceparent, payload::text as payload,
                       versao, tardio, status, tentativas
                from outbox where publicado_em is null order by sequencia limit ?""")
                .param(limite)
                .query((rs, i) -> new Pendente(rs.getLong("sequencia"), new EventoPublicado(rs.getObject("id", UUID.class),
                        rs.getString("source"), rs.getString("type"), rs.getString("aggregateid"), Instantes.doBanco(rs, "ocorrido_em"),
                        rs.getLong("versao"), rs.getBoolean("tardio"), Envio.Status.valueOf(rs.getString("status")), rs.getInt("tentativas"),
                        rs.getString("traceparent"), rs.getString("payload"))))
                .list();
    }

    public void marcarPublicados(List<Long> sequencias) {
        if (!sequencias.isEmpty()) {
            jdbc.sql("update outbox set publicado_em = now() where sequencia = any(?)").param(sequencias.toArray(Long[]::new)).update();
        }
    }

    public void apagarPublicados(Duration idade) {
        jdbc.sql("delete from outbox where publicado_em < now() - make_interval(secs => ?)").param((double) idade.toSeconds()).update();
    }

    /** No modo debezium ninguém marca {@code publicado_em}. O slot de replicação guarda o que ainda falta ler do log. */
    public void apagarCriados(Duration idade) {
        jdbc.sql("delete from outbox where criado_em < now() - make_interval(secs => ?)").param((double) idade.toSeconds()).update();
    }
}
