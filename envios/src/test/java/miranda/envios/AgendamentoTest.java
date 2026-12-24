package miranda.envios;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.TestPropertySource;

/** Com os agendamentos ligados, como em produção: o webhook chega ao histórico sem ninguém chamar o processador. */
@TestPropertySource(properties = "miranda.agendamentos=true")
@DirtiesContext
class AgendamentoTest extends BaseDeTeste {
    @Test
    void webhookChegaAoHistoricoSozinho() {
        cadastrar("V1", "veloz");
        webhook("veloz", "{\"id\":\"1\",\"shipment\":\"V1\",\"status\":\"PICKED_UP\",\"at\":\"2026-01-05T12:00:00Z\"}");
        await().atMost(Duration.ofSeconds(5)).untilAsserted(() -> assertThat(contar("envio_evento")).isEqualTo(2));
    }
}
