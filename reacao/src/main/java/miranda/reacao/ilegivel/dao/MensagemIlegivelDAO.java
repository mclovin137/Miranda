package miranda.reacao.ilegivel.dao;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class MensagemIlegivelDAO {

    private final JdbcClient jdbc;

    MensagemIlegivelDAO(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public void guardar(String chave, String cabecalhos, String corpo) {
        jdbc.sql("insert into evento_ilegivel (chave, cabecalhos, corpo) values (?, ?, ?)").params(chave, cabecalhos, corpo).update();
    }
}
