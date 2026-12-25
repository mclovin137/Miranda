package miranda.envios.bruto.rotina;

import miranda.envios.bruto.actor.ProcessarBrutosActor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "miranda.agendamentos", havingValue = "true", matchIfMissing = true)
class BrutoRotina {

    private final ProcessarBrutosActor processar;

    BrutoRotina(ProcessarBrutosActor processar) {
        this.processar = processar;
    }

    @Scheduled(fixedDelayString = "${miranda.processador.intervalo}")
    void processar() {
        processar.executar();
    }
}
