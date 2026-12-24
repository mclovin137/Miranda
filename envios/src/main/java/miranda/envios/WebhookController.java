package miranda.envios;

import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.regex.Pattern;
import miranda.contratos.Assinatura;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

/** Confere a assinatura, grava os bytes recebidos e só então responde 202. A tradução acontece depois. */
@RestController
class WebhookController {
    private static final Pattern TRACEPARENT = Pattern.compile("00-[0-9a-f]{32}-[0-9a-f]{16}-[0-9a-f]{2}");

    private final JdbcClient jdbc;
    private final Configuracao.Webhook config;
    private final Clock relogio;

    WebhookController(JdbcClient jdbc, Configuracao configuracao, Clock relogio) {
        this.jdbc = jdbc;
        this.config = configuracao.webhook();
        this.relogio = relogio;
    }

    @PostMapping("/webhooks/{transportadora}")
    ResponseEntity<Void> receber(@PathVariable String transportadora,
                                 @RequestHeader(name = "X-Miranda-Instante", defaultValue = "") String instante,
                                 @RequestHeader(name = "X-Miranda-Assinatura", defaultValue = "") String assinatura,
                                 @RequestHeader(name = "traceparent", required = false) String traceparent,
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
                        Instant.ofEpochSecond(epoch).atOffset(ZoneOffset.UTC), valido(traceparent))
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

    private static String valido(String traceparent) {
        return traceparent != null && TRACEPARENT.matcher(traceparent).matches() ? traceparent : null;
    }
}
