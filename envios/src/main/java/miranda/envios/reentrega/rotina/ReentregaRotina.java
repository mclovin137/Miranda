package miranda.envios.reentrega.rotina;

import miranda.envios.reentrega.actor.EscalarVencidosActor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "miranda.agendamentos", havingValue = "true", matchIfMissing = true)
class ReentregaRotina {

    private final EscalarVencidosActor escalar;

    ReentregaRotina(EscalarVencidosActor escalar) {
        this.escalar = escalar;
    }

    @Scheduled(fixedDelayString = "${miranda.reentrega.verificacao}")
    void escalar() {
        escalar.executar();
    }
}
