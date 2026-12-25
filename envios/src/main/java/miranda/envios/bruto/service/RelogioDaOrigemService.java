package miranda.envios.bruto.service;

import java.time.Duration;
import java.time.Instant;
import org.springframework.stereotype.Service;

@Service
public class RelogioDaOrigemService {

    private static final Duration FOLGA = Duration.ofHours(24);

    /** Aceitar travaria o relógio do envio no futuro e tornaria tardio tudo o que viesse depois. */
    public boolean adiantado(Instant ocorridoEm, Instant recebidoEm) {
        return ocorridoEm.isAfter(recebidoEm.plus(FOLGA));
    }
}
