package miranda.envios.manutencao.dao;

import java.time.Duration;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Apaga envios inteiros, com histórico e destinatário. Só o ambiente de demonstração liga isto. */
@Repository
public class RetencaoDAO {

    private final JdbcClient jdbc;

    RetencaoDAO(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Chamar dentro de uma transação: a tabela temporária some no fim dela. */
    public void apagarEnviosParados(Duration idade) {
        jdbc.sql("create temporary table vencido on commit drop as "
                + "select envio_id from envio_evento group by envio_id having max(gravado_em) < now() - make_interval(secs => ?)")
                .param((double) idade.toSeconds()).update();
        jdbc.sql("delete from envio_evento where envio_id in (select envio_id from vencido)").update();
        jdbc.sql("delete from destinatario where id in (select destinatario_id from envio where id in (select envio_id from vencido))").update();
        jdbc.sql("delete from envio where id in (select envio_id from vencido)").update();
    }
}
