package miranda.leitura.configuracao;

import miranda.contratos.EventoPublicado;
import miranda.leitura.ilegivel.actor.GuardarIlegivelActor;
import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.util.backoff.ExponentialBackOff;
import tools.jackson.core.JacksonException;

@Configuration
class Mensageria {

    /** Igual ao de envios. Quem subir primeiro cria o tópico, e o consumidor já encontra todas as partições. */
    @Bean
    NewTopic topicoDeEnvios(@Value("${miranda.kafka.particoes}") int particoes, @Value("${miranda.kafka.replicas}") int replicas) {
        return TopicBuilder.name(EventoPublicado.TOPICO).partitions(particoes).replicas(replicas).build();
    }

    /** Falha passageira (banco fora) tenta para sempre sem sair da partição, o que mantém a ordem do envio. */
    @Bean
    DefaultErrorHandler tratarErros(GuardarIlegivelActor guardar) {
        ExponentialBackOff espera = new ExponentialBackOff(500, 2);
        espera.setMaxInterval(30_000);
        DefaultErrorHandler tratador = new DefaultErrorHandler(guardar::executar, espera);
        tratador.addNotRetryableExceptions(IllegalArgumentException.class, JacksonException.class, DataIntegrityViolationException.class);
        return tratador;
    }
}
