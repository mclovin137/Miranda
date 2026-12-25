package miranda.envios.configuracao;

import java.time.Clock;
import miranda.contratos.EventoPublicado;
import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.task.ThreadPoolTaskSchedulerBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;

@Configuration
class Infraestrutura {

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
}
