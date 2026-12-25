package miranda.envios.bruto.actor;

import java.time.Clock;
import java.time.Instant;
import java.util.Locale;
import miranda.envios.bruto.dao.EventoBrutoDAO;
import miranda.envios.bruto.dominio.WebhookRecebido;
import miranda.envios.bruto.service.WebhookService;
import org.springframework.stereotype.Component;

/** Confere a assinatura e grava os bytes recebidos. A tradução acontece depois. */
@Component
public class ReceberEventoActor {

    private final WebhookService webhook;
    private final EventoBrutoDAO brutos;
    private final Clock relogio;

    ReceberEventoActor(WebhookService webhook, EventoBrutoDAO brutos, Clock relogio) {
        this.webhook = webhook;
        this.brutos = brutos;
        this.relogio = relogio;
    }

    /** Falso se a assinatura não confere; nesse caso nada é gravado. */
    public boolean executar(String transportadora, String instante, String assinatura, byte[] corpo, String traceparent) {
        long epoch = numero(instante);
        if (!webhook.confere(transportadora, epoch, corpo, assinatura, relogio.instant())) {
            return false;
        }
        brutos.gravar(new WebhookRecebido(transportadora, corpo, assinatura.toLowerCase(Locale.ROOT), Instant.ofEpochSecond(epoch), traceparent));
        return true;
    }

    private static long numero(String texto) {
        try {
            return Long.parseLong(texto);
        } catch (NumberFormatException e) {
            return Long.MIN_VALUE; // sempre fora da janela
        }
    }
}
