package miranda.envios;

import io.micrometer.tracing.Span;
import io.micrometer.tracing.Tracer;
import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import miranda.contratos.Assinatura;
import miranda.envios.configuracao.Configuracao;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

/** Confere a assinatura, grava os bytes recebidos e só então responde 202. A tradução acontece depois. */
@RestController
class WebhookController {
    private final JdbcClient jdbc;
    private final Configuracao.Webhook config;
    private final Clock relogio;
    private final Tracer tracer;

    WebhookController(JdbcClient jdbc, Configuracao configuracao, Clock relogio, Tracer tracer) {
        this.jdbc = jdbc;
        this.config = configuracao.webhook();
        this.relogio = relogio;
        this.tracer = tracer;
    }

    @PostMapping("/webhooks/{transportadora}")
    ResponseEntity<Void> receber(@PathVariable String transportadora,
                                 @RequestHeader(name = "X-Miranda-Instante", defaultValue = "") String instante,
                                 @RequestHeader(name = "X-Miranda-Assinatura", defaultValue = "") String assinatura,
                                 HttpServletRequest pedido) throws IOException {
        byte[] corpo = pedido.getInputStream().readNBytes(config.corpoMaximo() + 1);
        if (corpo.length > config.corpoMaximo()) {
            return ResponseEntity.status(413).build();
        }
        String segredo = config.segredos().get(transportadora);
        long epoch = numero(instante);
        // Transportadora desconhecida e assinatura errada recebem a mesma resposta.
        if (segredo == null || !Assinatura.confere(segredo.getBytes(StandardCharsets.UTF_8), epoch, corpo, assinatura, relogio.instant())) {
            return ResponseEntity.status(401).build();
        }
        jdbc.sql("""
                insert into evento_bruto (transportadora, corpo, assinatura, assinado_em, traceparent)
                values (?, ?, ?, ?, ?) on conflict (transportadora, assinatura) do nothing""")
                .params(transportadora, corpo, assinatura.toLowerCase(java.util.Locale.ROOT),
                        Instant.ofEpochSecond(epoch).atOffset(ZoneOffset.UTC), traceparent())
                .update();
        return ResponseEntity.accepted().build();
    }

    private static long numero(String texto) {
        try {
            return Long.parseLong(texto);
        } catch (NumberFormatException e) {
            return Long.MIN_VALUE; // sempre fora da janela
        }
    }

    /** O trace desta requisição viaja com o evento bruto, a outbox e a mensagem até os consumidores. */
    private String traceparent() {
        Span span = tracer.currentSpan();
        if (span == null || span.isNoop() || span.context().traceId().length() != 32) {
            return null;
        }
        String amostrado = Boolean.TRUE.equals(span.context().sampled()) ? "01" : "00";
        return "00-" + span.context().traceId() + "-" + span.context().spanId() + "-" + amostrado;
    }
}
