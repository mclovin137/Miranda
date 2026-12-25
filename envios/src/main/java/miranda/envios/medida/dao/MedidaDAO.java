package miranda.envios.medida.dao;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class MedidaDAO {

    private final JdbcClient jdbc;

    MedidaDAO(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public double brutosPendentes() {
        return ler("select count(*) from evento_bruto where situacao = 'PENDENTE'");
    }

    public double outboxPendentes() {
        return ler("select count(*) from outbox where publicado_em is null");
    }

    public double atrasoDaOutboxEmSegundos() {
        return ler("select coalesce(extract(epoch from now() - min(criado_em)), 0) from outbox where publicado_em is null");
    }

    public double revisoesAbertas() {
        return ler("select count(*) from evento_revisao where resolvido_em is null");
    }

    public double reentregasVencidas() {
        return ler("select count(*) from saga_reentrega where escalada_em is not null");
    }

    private double ler(String sql) {
        return jdbc.sql(sql).query(Double.class).single();
    }
}
