package miranda.envios.bruto.service;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Map;
import miranda.contratos.Assinatura;
import miranda.envios.configuracao.Configuracao;
import org.springframework.stereotype.Service;

@Service
public class WebhookService {

    private final Map<String, String> segredos;

    WebhookService(Configuracao configuracao) {
        this.segredos = Map.copyOf(configuracao.webhook().segredos());
    }

    /** Transportadora desconhecida e assinatura errada recebem a mesma resposta. */
    public boolean confere(String transportadora, long instanteEpoch, byte[] corpo, String assinatura, Instant agora) {
        String segredo = segredos.get(transportadora);
        return segredo != null && Assinatura.confere(segredo.getBytes(StandardCharsets.UTF_8), instanteEpoch, corpo, assinatura, agora);
    }
}
