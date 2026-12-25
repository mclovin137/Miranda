package miranda.envios.manutencao.rotina;

import miranda.envios.manutencao.actor.LimparActor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "miranda.agendamentos", havingValue = "true", matchIfMissing = true)
public class LimpezaRotina {

    private final LimparActor limpar;

    LimpezaRotina(LimparActor limpar) {
        this.limpar = limpar;
    }

    @Scheduled(cron = "0 30 3 * * *")
    public void limpar() {
        limpar.executar();
    }
}
