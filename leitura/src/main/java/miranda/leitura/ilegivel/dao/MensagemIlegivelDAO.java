package miranda.leitura.ilegivel.dao;

import miranda.leitura.ilegivel.dominio.MensagemIlegivel;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class MensagemIlegivelDAO {

    private final JdbcClient jdbc;

    MensagemIlegivelDAO(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public void guardar(MensagemIlegivel m) {
        jdbc.sql("""
                insert into evento_ilegivel (topico, particao, posicao, chave, cabecalhos, corpo, erro)
                values (?, ?, ?, ?, ?, ?, ?) on conflict do nothing""")
                .params(m.topico(), m.particao(), m.posicao(), m.chave(), m.cabecalhos(), m.corpo(), m.erro()).update();
    }
}
