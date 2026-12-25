package miranda.envios.reentrega.actor;

import java.time.Clock;
import java.util.List;
import miranda.envios.reentrega.dao.ReentregaDAO;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class EscalarVencidosActor {

    private static final Logger LOG = LoggerFactory.getLogger(EscalarVencidosActor.class);

    private final ReentregaDAO reentregas;
    private final Clock relogio;

    public EscalarVencidosActor(ReentregaDAO reentregas, Clock relogio) {
        this.reentregas = reentregas;
        this.relogio = relogio;
    }

    /** @return quantos prazos venceram e foram passados ao atendimento agora */
    public int executar() {
        List<String> vencidos = reentregas.escalarVencidos(relogio.instant());
        vencidos.forEach(id -> LOG.warn("prazo de reentrega vencido no envio {}", id));
        return vencidos.size();
    }
}
