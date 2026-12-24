package miranda.envios;

import java.time.Clock;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Configuration
class Agendamentos {
    @Bean
    Clock relogio() {
        return Clock.systemUTC();
    }

    /** Separado para os testes chamarem o processador no momento que quiserem. */
    @Component
    @ConditionalOnProperty(name = "miranda.agendamentos", havingValue = "true", matchIfMissing = true)
    static class Processar {
        private final ProcessadorDeBrutos processador;

        Processar(ProcessadorDeBrutos processador) {
            this.processador = processador;
        }

        @Scheduled(fixedDelayString = "${miranda.processador.intervalo}")
        void processar() {
            processador.processarPendentes();
        }
    }
}
