package miranda.envios;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import miranda.envios.bruto.dao.EventoBrutoDAO;
import miranda.envios.manutencao.actor.LimparActor;
import miranda.envios.manutencao.dao.RetencaoDAO;
import miranda.envios.outbox.dao.OutboxDAO;
import miranda.envios.outbox.dominio.ModoDaOutbox;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionTemplate;

class OperacaoTest extends BaseDeTeste {
    private static final String COLETA = "{\"id\":\"%s\",\"shipment\":\"%s\",\"status\":\"PICKED_UP\",\"at\":\"2026-01-05T12:00:00Z\"}";
    @Autowired TransactionTemplate transacao;
    @Autowired EventoBrutoDAO brutos;
    @Autowired OutboxDAO outbox;
    @Autowired RetencaoDAO parados;

    @Test
    void metricasMostramAsFilas() {
        cadastrar("V1", "veloz");
        webhook("veloz", COLETA.formatted("1", "V1"));
        String metricas = enviar(pedido("/actuator/prometheus").GET()).body();
        assertThat(metricas).contains("miranda_brutos_pendentes 1.0", "miranda_outbox_pendentes 1.0", "miranda_outbox_atraso_segundos ");
    }

    @Test
    void limpezaPreservaPendenteRevisaoEHistorico() {
        cadastrar("V1", "veloz");
        webhook("veloz", COLETA.formatted("1", "V1"));
        webhook("veloz", COLETA.formatted("2", "NAO-EXISTE"));
        processador.executar();
        webhook("veloz", COLETA.formatted("3", "V1"));
        jdbc.sql("update evento_bruto set processado_em = processado_em - interval '8 days'").update();
        jdbc.sql("update outbox set criado_em = now() - interval '8 days'").update();
        jdbc.sql("update outbox set publicado_em = now() - interval '8 days' where versao = 1").update();

        limpar(null, ModoDaOutbox.CONSULTA);
        assertThat(jdbc.sql("select situacao from evento_bruto order by id").query(String.class).list()).containsExactly("REVISAO", "PENDENTE");
        assertThat(contar("outbox")).as("a não publicada fica").isEqualTo(1);
        assertThat(contar("envio_evento")).isEqualTo(2);
        limpar(null, ModoDaOutbox.DEBEZIUM);
        assertThat(contar("outbox")).isZero();
    }

    @Test
    void limpezaDeDemonstracaoApagaSoEnvioParado() {
        cadastrar("V1", "veloz");
        limpar(Duration.ofDays(30), ModoDaOutbox.CONSULTA);
        assertThat(contar("envio")).isEqualTo(1);
        limpar(Duration.ZERO, ModoDaOutbox.CONSULTA);
        assertThat(contar("envio")).isZero();
        assertThat(contar("envio_evento")).isZero();
    }

    private void limpar(Duration envios, ModoDaOutbox modo) {
        transacao.executeWithoutResult(t -> new LimparActor(brutos, outbox, parados, new LimparActor.Retencao(Duration.ofDays(7), envios), modo).executar());
    }
}
