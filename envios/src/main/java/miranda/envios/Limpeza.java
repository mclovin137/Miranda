package miranda.envios;

import java.time.Duration;
import miranda.envios.outbox.dominio.ModoDaOutbox;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Apaga o que já cumpriu o papel. O que está pendente ou em revisão nunca é apagado aqui. */
@Component
class Limpeza {
    @ConfigurationProperties("miranda.retencao")
    record Retencao(Duration transitorios, Duration envios) {}

    private final JdbcClient jdbc;
    private final Retencao retencao;

    private final String publicada;

    Limpeza(JdbcClient jdbc, Retencao retencao, @Value("${miranda.outbox.modo}") ModoDaOutbox modo) {
        this.jdbc = jdbc;
        this.retencao = retencao;
        // No modo debezium ninguém marca publicado_em. O slot de replicação guarda o que ainda falta ler do log.
        this.publicada = modo == ModoDaOutbox.CONSULTA ? "publicado_em" : "criado_em";
    }

    @Scheduled(cron = "0 30 3 * * *")
    @Transactional
    public void limpar() {
        double transitorios = retencao.transitorios().toSeconds();
        jdbc.sql("delete from evento_bruto where situacao in ('APLICADO', 'REPETIDO') and processado_em < now() - make_interval(secs => ?)")
                .param(transitorios).update();
        jdbc.sql("delete from outbox where " + publicada + " < now() - make_interval(secs => ?)").param(transitorios).update();
        if (retencao.envios() != null) {
            limparEnvios(retencao.envios().toSeconds());
        }
    }

    private void limparEnvios(double segundos) {
        jdbc.sql("create temporary table vencido on commit drop as "
                + "select envio_id from envio_evento group by envio_id having max(gravado_em) < now() - make_interval(secs => ?)")
                .param(segundos).update();
        jdbc.sql("delete from envio_evento where envio_id in (select envio_id from vencido)").update();
        jdbc.sql("delete from destinatario where id in (select destinatario_id from envio where id in (select envio_id from vencido))").update();
        jdbc.sql("delete from envio where id in (select envio_id from vencido)").update();
    }
}
