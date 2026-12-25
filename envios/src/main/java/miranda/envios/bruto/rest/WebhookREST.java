package miranda.envios.bruto.rest;

import io.micrometer.tracing.Span;
import io.micrometer.tracing.Tracer;
import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import miranda.envios.bruto.actor.ReceberEventoActor;
import miranda.envios.configuracao.Configuracao;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

/** O corpo é lido em bytes, porque é sobre eles que a assinatura foi feita. Responde 202 só depois de gravar. */
@RestController
class WebhookREST {

    private final ReceberEventoActor receber;
    private final int corpoMaximo;
    private final Tracer tracer;

    WebhookREST(ReceberEventoActor receber, Configuracao configuracao, Tracer tracer) {
        this.receber = receber;
        this.corpoMaximo = configuracao.webhook().corpoMaximo();
        this.tracer = tracer;
    }

    @PostMapping("/webhooks/{transportadora}")
    ResponseEntity<Void> receber(@PathVariable String transportadora,
                                 @RequestHeader(name = "X-Miranda-Instante", defaultValue = "") String instante,
                                 @RequestHeader(name = "X-Miranda-Assinatura", defaultValue = "") String assinatura,
                                 HttpServletRequest pedido) throws IOException {
        byte[] corpo = pedido.getInputStream().readNBytes(corpoMaximo + 1);
        if (corpo.length > corpoMaximo) {
            return ResponseEntity.status(413).build();
        }
        return receber.executar(transportadora, instante, assinatura, corpo, traceparent())
                ? ResponseEntity.accepted().build() : ResponseEntity.status(401).build();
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
