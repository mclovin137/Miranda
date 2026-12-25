package miranda.envios.reentrega.dao;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import miranda.envios.comum.Instantes;
import miranda.envios.reentrega.dominio.Etapa;
import miranda.envios.reentrega.dominio.Pendencia;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** O prazo fica no banco: reiniciar a aplicação não perde nem reinicia a contagem. */
@Repository
public class ReentregaDAO {

    private final JdbcClient jdbc;

    ReentregaDAO(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public void criarOuMudar(String envioId, Etapa etapa, Instant prazo) {
        jdbc.sql("""
                insert into saga_reentrega (etapa, prazo, envio_id) values (?, ?::timestamptz, ?)
                on conflict (envio_id) do update set etapa = excluded.etapa, prazo = excluded.prazo, escalada_em = null, atualizada_em = now()""")
                .params(etapa.name(), paraBanco(prazo), envioId).update();
    }

    public void mudarSeExistir(String envioId, Etapa etapa, Instant prazo) {
        jdbc.sql("update saga_reentrega set etapa = ?, prazo = ?::timestamptz, escalada_em = null, atualizada_em = now() where envio_id = ?")
                .params(etapa.name(), paraBanco(prazo), envioId).update();
    }

    /** Cada prazo vencido sai daqui uma vez só. */
    public List<String> escalarVencidos(Instant agora) {
        return jdbc.sql("""
                update saga_reentrega set escalada_em = ?, atualizada_em = now()
                where escalada_em is null and prazo <= ? returning envio_id""")
                .params(paraBanco(agora), paraBanco(agora)).query(String.class).list();
    }

    public List<Pendencia> escaladas(int limite) {
        return jdbc.sql("select envio_id, etapa, prazo, escalada_em from saga_reentrega where escalada_em is not null order by prazo limit ?")
                .param(limite)
                .query((rs, i) -> new Pendencia(rs.getString("envio_id"), rs.getString("etapa"), Instantes.doBanco(rs, "prazo"),
                        Instantes.doBanco(rs, "escalada_em")))
                .list();
    }

    private static OffsetDateTime paraBanco(Instant instante) {
        return instante == null ? null : Instantes.paraBanco(instante);
    }
}
