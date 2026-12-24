package miranda.envios;

import java.time.Clock;
import miranda.contratos.EventoPublicado;
import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.task.ThreadPoolTaskSchedulerBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaAdmin;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Configuration
class Agendamentos {
    enum Modo { CONSULTA, DEBEZIUM }

    @Bean
    Clock relogio() {
        return Clock.systemUTC();
    }

    @Bean
    NewTopic topicoDeEnvios(@Value("${miranda.kafka.particoes}") int particoes, @Value("${miranda.kafka.replicas}") int replicas) {
        return TopicBuilder.name(EventoPublicado.TOPICO).partitions(particoes).replicas(replicas).build();
    }

    /** Uma linha por agendamento: Kafka parado não pode atrasar a tradução dos eventos brutos. */
    @Bean
    ThreadPoolTaskSchedulerBuilder agendador() {
        return new ThreadPoolTaskSchedulerBuilder().poolSize(3).threadNamePrefix("agendado-");
    }

    /** Separado para os testes chamarem o processador no momento que quiserem. */
    @Component
    @ConditionalOnProperty(name = "miranda.agendamentos", havingValue = "true", matchIfMissing = true)
    static class Processar {
        private final ProcessadorDeBrutos processador;
        private final PublicadorDaOutbox publicador;
        private final Reentrega reentrega;
        private final Limpeza limpeza;
        private final boolean publicarPorConsulta;
        private final KafkaAdmin admin;
        private boolean topicoPronto;

        Processar(ProcessadorDeBrutos processador, PublicadorDaOutbox publicador, Reentrega reentrega,
                  Limpeza limpeza, @Value("${miranda.outbox.modo}") Modo modo, KafkaAdmin admin) {
            this.processador = processador;
            this.publicador = publicador;
            this.reentrega = reentrega;
            this.limpeza = limpeza;
            this.admin = admin;
            this.publicarPorConsulta = modo == Modo.CONSULTA;
        }

        @Scheduled(fixedDelayString = "${miranda.processador.intervalo}")
        void processar() {
            processador.processarPendentes();
        }

        @Scheduled(fixedDelayString = "${miranda.outbox.intervalo}")
        void publicar() {
            // A aplicação pode ter subido com o Kafka fora do ar; nesse caso o tópico é criado quando ele voltar.
            topicoPronto = topicoPronto || admin.initialize();
            if (topicoPronto && publicarPorConsulta) {
                publicador.publicarPendentes();
            }
        }

        @Scheduled(fixedDelayString = "${miranda.reentrega.verificacao}")
        void escalar() {
            reentrega.escalarVencidos();
        }

        @Scheduled(cron = "0 30 3 * * *")
        void limpar() {
            limpeza.limpar();
        }
    }
}
