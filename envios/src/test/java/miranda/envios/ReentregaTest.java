package miranda.envios;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import miranda.contratos.Envio;
import miranda.envios.historico.dao.HistoricoDAO;
import miranda.envios.reentrega.actor.EscalarVencidosActor;
import miranda.envios.reentrega.dao.ReentregaDAO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class ReentregaTest extends BaseDeTeste {
    @Autowired HistoricoDAO historico;
    @Autowired ReentregaDAO reentregas;
    private int hora;

    @BeforeEach
    void cadastrarEnvio() {
        hora = 0;
        cadastrar("V1", "veloz");
    }

    @Test
    void terceiraFalhaPedeDevolucaoUmaVezEOFimEncerraOPrazo() {
        for (int i = 0; i < 3; i++) {
            fato("OUT_FOR_DELIVERY");
            assertThat(etapa()).isEqualTo(i == 0 ? "sem saga" : "TENTATIVA_EM_CURSO");
            assertThat(contar(PEDIDOS)).isZero();
            fato("FAILED_ABSENT");
        }
        assertThat(etapa()).isEqualTo("AGUARDANDO_DEVOLUCAO");
        fato("FAILED_ABSENT");
        assertThat(contar(PEDIDOS)).as("quarta falha não pede de novo").isEqualTo(1);
        assertThat(contar("outbox where type = 'miranda.envio.DevolucaoSolicitada'")).isEqualTo(1);
        assertThat(historico.listar("V1").getLast().status()).isEqualTo(Envio.Status.COM_OCORRENCIA);
        fato("RETURNED");
        assertThat(etapa()).isEqualTo("CONCLUIDA");
        assertThat(contar("saga_reentrega where prazo is not null")).isZero();
    }

    @Test
    void avariaNaoAbrePrazoDeReentrega() {
        fato("DAMAGED");
        assertThat(etapa()).isEqualTo("sem saga");
    }

    /** Aceite da etapa 6: outra instância, criada depois, encontra o mesmo prazo e escala uma vez. */
    @Test
    void reiniciarNaoPerdePrazo() {
        fato("FAILED_ADDRESS");
        assertThat(etapa()).isEqualTo("AGUARDANDO_TENTATIVA");
        assertThat(aoReiniciarEm(Duration.ofHours(23)).executar()).isZero();
        assertThat(aoReiniciarEm(Duration.ofHours(25)).executar()).isEqualTo(1);
        assertThat(aoReiniciarEm(Duration.ofHours(26)).executar()).isZero();
        assertThat(interno("GET", "/interno/reentregas/vencidas", null).body()).contains("\"V1\"", "AGUARDANDO_TENTATIVA");
        fato("OUT_FOR_DELIVERY");
        assertThat(interno("GET", "/interno/reentregas/vencidas", null).body()).isEqualTo("[]");
    }

    private static final String PEDIDOS = "envio_evento where tipo = 'miranda.envio.DevolucaoSolicitada'";

    private EscalarVencidosActor aoReiniciarEm(Duration depois) {
        return new EscalarVencidosActor(reentregas, Clock.fixed(Instant.now().plus(depois), ZoneOffset.UTC));
    }

    private void fato(String codigo) {
        hora++;
        webhook("veloz", "{\"id\":\"%d\",\"shipment\":\"V1\",\"status\":\"%s\",\"at\":\"2026-01-05T%02d:00:00Z\"}".formatted(hora, codigo, hora));
        processador.processarPendentes();
    }

    private String etapa() {
        return jdbc.sql("select etapa from saga_reentrega where envio_id = 'V1'").query(String.class).optional().orElse("sem saga");
    }
}
