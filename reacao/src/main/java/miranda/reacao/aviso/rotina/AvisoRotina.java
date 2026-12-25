package miranda.reacao.aviso.rotina;

import miranda.reacao.aviso.actor.EnviarPendentesActor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "miranda.agendamentos", havingValue = "true", matchIfMissing = true)
public class AvisoRotina {

    private final EnviarPendentesActor enviar;

    public AvisoRotina(EnviarPendentesActor enviar) {
        this.enviar = enviar;
    }

    @Scheduled(fixedDelayString = "${miranda.avisos.intervalo}")
    public void enviarAvisos() {
        enviar.executar();
    }
}
