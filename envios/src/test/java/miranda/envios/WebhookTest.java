package miranda.envios;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpRequest;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class WebhookTest extends BaseDeTeste {
    @Test
    void gravaAntesDeResponder202() {
        assertThat(webhook("veloz", "{\"a\": 1}").statusCode()).isEqualTo(202);
        assertThat(jdbc.sql("select convert_from(corpo, 'UTF8') from evento_bruto").query(String.class).single()).isEqualTo("{\"a\": 1}");
    }

    @Test
    void recusaSemGravar() {
        long agora = Instant.now().getEpochSecond();
        assertThat(webhook("veloz", "{}", agora, "outro-segredo").statusCode()).isEqualTo(401);
        assertThat(webhook("veloz", "{}", agora - 600, SEGREDO).statusCode()).isEqualTo(401);
        assertThat(webhook("desconhecida", "{}").statusCode()).isEqualTo(401);
        assertThat(enviar(pedido("/webhooks/veloz").POST(HttpRequest.BodyPublishers.ofString("{}"))).statusCode()).isEqualTo(401);
        assertThat(webhook("veloz", "x".repeat(262_145)).statusCode()).isEqualTo(413);
        assertThat(contar("evento_bruto")).isZero();
    }

    @Test
    void requisicaoCapturadaEReenviadaOcupaUmaLinhaSo() {
        long agora = Instant.now().getEpochSecond();
        webhook("veloz", "{}", agora, SEGREDO);
        assertThat(webhook("veloz", "{}", agora, SEGREDO).statusCode()).isEqualTo(202);
        assertThat(contar("evento_bruto")).isEqualTo(1);
    }

    @Test
    void areaInternaExigeToken() {
        for (String caminho : new String[] {"/envios/E/historico", "/actuator/health/qualquer", "/caminho-inexistente"}) {
            assertThat(enviar(pedido(caminho).GET()).statusCode()).as(caminho).isIn(401, 404);
        }
        assertThat(enviar(pedido("/envios").POST(HttpRequest.BodyPublishers.ofString("{}"))).statusCode()).isEqualTo(401);
        assertThat(enviar(pedido("/envios/E/historico").header("Authorization", "Bearer errado").GET()).statusCode()).isEqualTo(401);
        assertThat(enviar(pedido("/actuator/health").GET()).statusCode()).isEqualTo(200);
    }
}
