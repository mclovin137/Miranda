package miranda.envios.envio.dao;

import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class EnvioDAO {

    private final JdbcClient jdbc;

    EnvioDAO(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Trava a linha até o fim da transação e devolve a transportadora do envio. */
    public Optional<String> travar(String id) {
        return jdbc.sql("select transportadora from envio where id = ? for update").param(id).query(String.class).optional();
    }

    public void mudarVersao(String id, long versao) {
        jdbc.sql("update envio set versao = ? where id = ?").params(versao, id).update();
    }
}
