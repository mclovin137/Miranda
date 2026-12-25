package miranda.envios.historico.dao;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.UUID;
import miranda.contratos.Envio;
import miranda.contratos.EventoPublicado;
import miranda.contratos.Eventos;
import miranda.envios.comum.Instantes;
import miranda.envios.historico.dominio.FatoGravado;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Só insere e lê: o banco recusa alteração de fato gravado. */
@Repository
public class HistoricoDAO {

    private static final String COLUNAS = """
            envio_id, versao, evento_id, tipo, origem, payload::text as payload, tardio, status, tentativas, traceparent, ocorrido_em""";

    private final JdbcClient jdbc;

    HistoricoDAO(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public boolean existe(UUID eventoId) {
        return jdbc.sql("select exists (select 1 from envio_evento where evento_id = ?)").param(eventoId).query(Boolean.class).single();
    }

    public List<EventoPublicado> listar(String envioId) {
        return jdbc.sql("select " + COLUNAS + " from envio_evento where envio_id = ? order by versao").param(envioId).query(HistoricoDAO::ler).list();
    }

    public List<FatoGravado> pagina(long apos, int limite) {
        return jdbc.sql("select posicao, " + COLUNAS + " from envio_evento where posicao > ? order by posicao limit ?").params(apos, limite)
                .query((rs, i) -> new FatoGravado(rs.getLong("posicao"), ler(rs, i))).list();
    }

    public void gravar(EventoPublicado e, Long eventoBrutoId) {
        jdbc.sql("""
                insert into envio_evento (envio_id, versao, evento_id, tipo, esquema_versao, origem, payload, tardio, status,
                                          tentativas, traceparent, ocorrido_em, evento_bruto_id)
                values (?, ?, ?, ?, ?, ?, ?::jsonb, ?, ?, ?, ?, ?, ?)""")
                .params(e.envioId(), e.versao(), e.id(), e.tipo(), Eventos.VERSAO_DO_ESQUEMA, e.origem(), e.dados(), e.tardio(),
                        e.status().name(), e.tentativas(), e.traceparent(), Instantes.paraBanco(e.ocorridoEm()), eventoBrutoId)
                .update();
    }

    private static EventoPublicado ler(ResultSet rs, int linha) throws SQLException {
        return new EventoPublicado(rs.getObject("evento_id", UUID.class), rs.getString("origem"), rs.getString("tipo"),
                rs.getString("envio_id"), Instantes.doBanco(rs, "ocorrido_em"), rs.getLong("versao"), rs.getBoolean("tardio"),
                Envio.Status.valueOf(rs.getString("status")), rs.getInt("tentativas"), rs.getString("traceparent"), rs.getString("payload"));
    }
}
