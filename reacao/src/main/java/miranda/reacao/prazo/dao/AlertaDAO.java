package miranda.reacao.prazo.dao;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import miranda.reacao.prazo.dominio.Alerta;
import miranda.reacao.prazo.dominio.AlertaGuardado;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class AlertaDAO {

    private final JdbcClient jdbc;

    AlertaDAO(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** O mesmo alerta entregue de novo não cria outra linha. */
    public void guardar(Alerta a) {
        jdbc.sql("insert into alerta_prazo (envio_id, status, desde) values (?, ?, ?) on conflict do nothing")
                .params(a.envioId(), a.status().name(), a.desde().atOffset(ZoneOffset.UTC)).update();
    }

    public List<AlertaGuardado> doEnvio(String envioId, int limite) {
        return jdbc.sql("select status, desde, criado_em from alerta_prazo where envio_id = ? order by desde limit ?").params(envioId, limite)
                .query((rs, i) -> new AlertaGuardado(rs.getString("status"), rs.getObject("desde", OffsetDateTime.class).toInstant(),
                        rs.getObject("criado_em", OffsetDateTime.class).toInstant())).list();
    }
}
