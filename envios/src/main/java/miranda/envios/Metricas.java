package miranda.envios;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.binder.MeterBinder;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** Filas internas: se crescem, algo parou. O atraso dos consumidores do Kafka já vem do cliente. */
@Component
class Metricas implements MeterBinder {
    private final JdbcClient jdbc;

    Metricas(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void bindTo(MeterRegistry registro) {
        medir(registro, "miranda.brutos.pendentes", "select count(*) from evento_bruto where situacao = 'PENDENTE'");
        medir(registro, "miranda.outbox.pendentes", "select count(*) from outbox where publicado_em is null");
        medir(registro, "miranda.outbox.atraso.segundos",
                "select coalesce(extract(epoch from now() - min(criado_em)), 0) from outbox where publicado_em is null");
        medir(registro, "miranda.revisao.abertas", "select count(*) from evento_revisao where resolvido_em is null");
        medir(registro, "miranda.reentregas.vencidas", "select count(*) from saga_reentrega where escalada_em is not null");
    }

    private void medir(MeterRegistry registro, String nome, String sql) {
        Gauge.builder(nome, () -> jdbc.sql(sql).query(Double.class).single()).register(registro);
    }
}
