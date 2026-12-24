package miranda.simulador;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class AlimentadorTest {
    private static final Instant AGORA = Instant.parse("2026-12-24T15:00:00Z");
    private final List<String> recebidos = Collections.synchronizedList(new ArrayList<>());
    private volatile int resposta = 202;
    private HttpServer miranda;

    @BeforeEach
    void subir() throws IOException {
        miranda = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        miranda.createContext("/", x -> {
            recebidos.add(x.getRequestURI().getPath() + " " + new String(x.getRequestBody().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8));
            x.sendResponseHeaders(resposta, -1);
            x.close();
        });
        miranda.start();
    }

    @AfterEach
    void descer() { miranda.stop(0); }

    @Test
    void enviaCadaFatoUmaVezENuncaDoFuturo() throws Exception {
        Alimentador a = em(AGORA);
        int primeira = a.rodada();
        assertThat(primeira).isPositive();
        assertThat(a.rodada()).isZero();
        assertThat(recebidos).filteredOn(r -> r.startsWith("/webhooks/")).hasSize(primeira);
        assertThat(recebidos.getFirst()).startsWith("/envios ");
        for (int i = 0; i <= 7; i++) {
            assertThat(a.vencidas(LocalDate.of(2026, 12, 24).minusDays(i), AGORA)).noneMatch(c -> c.ocorridoEm().isAfter(AGORA));
        }
        assertThat(em(AGORA.plusSeconds(6 * 3600)).rodada()).as("com o tempo, vencem mais fatos").isGreaterThan(primeira);
    }

    @Test
    void falhaRecomecaDoMesmoPonto() throws Exception {
        Alimentador a = em(AGORA);
        resposta = 503;
        assertThatThrownBy(a::rodada).isInstanceOf(IOException.class);
        assertThat(recebidos).hasSize(1);
        resposta = 202;
        assertThat(a.rodada()).isEqualTo(em(AGORA).rodada());
    }

    private Alimentador em(Instant instante) {
        return new Alimentador(URI.create("http://localhost:" + miranda.getAddress().getPort()), Map.of("veloz", "segredo-a", "rotasul", "segredo-b"), "token", 5,
                Clock.fixed(instante, ZoneOffset.UTC));
    }
}
