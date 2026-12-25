package miranda.reacao.aviso.dao;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class MensagemSimuladaDAO {

    private final JdbcClient jdbc;

    MensagemSimuladaDAO(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public void gravar(long avisoId, String envioId, String texto) {
        jdbc.sql("insert into mensagem_simulada (aviso_id, envio_id, texto) values (?, ?, ?)").params(avisoId, envioId, texto).update();
    }
}
