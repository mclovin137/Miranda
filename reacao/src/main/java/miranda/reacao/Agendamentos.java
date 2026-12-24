package miranda.reacao;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "miranda.agendamentos", havingValue = "true", matchIfMissing = true)
class Agendamentos {
    private final EnviadorDeAvisos enviador;

    Agendamentos(EnviadorDeAvisos enviador) {
        this.enviador = enviador;
    }

    @Scheduled(fixedDelayString = "${miranda.avisos.intervalo}")
    void enviarAvisos() {
        enviador.enviarPendentes();
    }
}
