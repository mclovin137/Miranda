package miranda.envios.envio.dao;

import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Único lugar com dado pessoal. */
@Repository
public class DestinatarioDAO {

    private final JdbcClient jdbc;

    DestinatarioDAO(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public void vincular(String envioId, String nome, String contato, byte[] cpfHmac) {
        UUID id = UUID.randomUUID();
        jdbc.sql("insert into destinatario (id, nome, contato, cpf_hmac) values (?, ?, ?, ?)").params(id, nome, contato, cpfHmac).update();
        jdbc.sql("update envio set destinatario_id = ? where id = ?").params(id, envioId).update();
    }

    /** Sem limite de propósito: quem pede a exclusão dos próprios dados precisa ver todos os envios. */
    public List<String> enviosDoCpf(byte[] cpfHmac) {
        return jdbc.sql("select e.id from envio e join destinatario d on d.id = e.destinatario_id where d.cpf_hmac = ? order by e.id")
                .param(cpfHmac).query(String.class).list();
    }

    /** Falso se o envio não tinha destinatário. Os fatos do envio ficam. */
    public boolean excluir(String envioId) {
        return jdbc.sql("delete from destinatario where id = (select destinatario_id from envio where id = ?)").param(envioId).update() > 0;
    }
}
