package miranda.envios.envio.dao;

import java.util.Optional;
import miranda.envios.envio.dominio.Cadastro;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class EnvioDAO {

    private final JdbcClient jdbc;

    EnvioDAO(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Falso se o id já existe. */
    public boolean criar(Cadastro c) {
        return jdbc.sql("insert into envio (id, transportadora, cidade_destino) values (?, ?, ?) on conflict do nothing")
                .params(c.id(), c.transportadora(), c.cidadeDestino()).update() == 1;
    }

    public Cadastro buscar(String id) {
        return jdbc.sql("select id, transportadora, cidade_destino from envio where id = ?").param(id).query(Cadastro.class).single();
    }

    /** Trava a linha até o fim da transação e devolve a transportadora do envio. */
    public Optional<String> travar(String id) {
        return jdbc.sql("select transportadora from envio where id = ? for update").param(id).query(String.class).optional();
    }

    public void mudarVersao(String id, long versao) {
        jdbc.sql("update envio set versao = ? where id = ?").params(versao, id).update();
    }
}
