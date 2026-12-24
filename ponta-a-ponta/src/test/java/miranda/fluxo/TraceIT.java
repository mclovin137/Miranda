package miranda.fluxo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.Test;

/** Um coletor OTLP falso recebe os spans das três aplicações e confere que o id do trace é o mesmo. */
class TraceIT {
    @Test
    void umTraceAtravessaWebhookKafkaEConsumidores() throws Exception {
        List<String> exportados = new CopyOnWriteArrayList<>();
        HttpServer coletor = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        coletor.createContext("/v1/traces", x -> {
            // Os campos de texto e bytes do protobuf aparecem inteiros; basta procurar por eles.
            exportados.add(new String(x.getRequestBody().readAllBytes(), StandardCharsets.ISO_8859_1));
            x.sendResponseHeaders(200, -1);
            x.close();
        });
        coletor.start();
        String endereco = "http://localhost:" + coletor.getAddress().getPort() + "/v1/traces";
        try (Ambiente sistema = new Ambiente(Map.of("MANAGEMENT_OPENTELEMETRY_TRACING_EXPORT_OTLP_ENDPOINT", endereco,
                "MIRANDA_TRACE_AMOSTRA", "1.0"), "envios", "leitura", "reacao")) {
            sistema.post("envios", "/envios", "{\"id\":\"T1\",\"transportadora\":\"veloz\",\"cidadeDestino\":\"Goiania\"}");
            sistema.webhook("veloz", "{\"id\":\"1\",\"shipment\":\"T1\",\"status\":\"DELIVERED\",\"at\":\"2026-01-05T12:00:00Z\"}");
            String traceparent = await().atMost(Duration.ofSeconds(20)).until(() -> sistema.db("envios")
                    .sql("select traceparent from envio_evento where versao = 2").query(String.class).optional().orElse(null), t -> t != null);
            String trace = new String(HexFormat.of().parseHex(traceparent.split("-")[1]), StandardCharsets.ISO_8859_1);
            for (String aplicacao : List.of("envios", "leitura", "reacao")) {
                await(aplicacao).atMost(Duration.ofSeconds(30)).until(() ->
                        exportados.stream().anyMatch(lote -> lote.contains(trace) && lote.contains(aplicacao)));
            }
            assertThat(exportados).noneMatch(lote -> lote.contains(Ambiente.SEGREDO) || lote.contains(Ambiente.TOKEN));
        } finally {
            coletor.stop(0);
        }
    }
}
