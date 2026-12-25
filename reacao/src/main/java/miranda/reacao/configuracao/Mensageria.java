package miranda.reacao.configuracao;

import miranda.contratos.EventoPublicado;
import miranda.reacao.prazo.integracao.MonitorDePrazo;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.streams.KafkaStreams;
import org.apache.kafka.streams.StreamsBuilder;
import org.apache.kafka.streams.Topology;
import org.apache.kafka.streams.errors.StreamsUncaughtExceptionHandler.StreamThreadExceptionResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.HealthIndicator;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.annotation.EnableKafkaStreams;
import org.springframework.kafka.config.KafkaStreamsInfrastructureCustomizer;
import org.springframework.kafka.config.StreamsBuilderFactoryBean;
import org.springframework.kafka.config.StreamsBuilderFactoryBeanConfigurer;
import org.springframework.kafka.config.TopicBuilder;

@Configuration
@EnableKafkaStreams
public class Mensageria {
    private static final Logger LOG = LoggerFactory.getLogger(Mensageria.class);

    /** Os dois tópicos precisam existir antes do Streams partir, mesmo que envios ainda não tenha subido. */
    @Bean
    NewTopic topicoDeEnvios(@Value("${miranda.kafka.particoes}") int particoes, @Value("${miranda.kafka.replicas}") int replicas) {
        return TopicBuilder.name(EventoPublicado.TOPICO).partitions(particoes).replicas(replicas).build();
    }

    @Bean
    NewTopic topicoDeAlertas(@Value("${miranda.kafka.replicas}") int replicas) {
        return TopicBuilder.name(MonitorDePrazo.TOPICO_DE_ALERTAS).partitions(1).replicas(replicas).build();
    }

    @Bean
    StreamsBuilderFactoryBeanConfigurer monitor(Configuracao configuracao) {
        return fabrica -> {
            fabrica.setStreamsUncaughtExceptionHandler(Mensageria::reiniciar);
            fabrica.setInfrastructureCustomizer(new KafkaStreamsInfrastructureCustomizer() {
                @Override
                public void configureTopology(Topology topologia) {
                    MonitorDePrazo.acrescentar(topologia, configuracao.prazo());
                }

                @Override
                public void configureBuilder(StreamsBuilder construtor) {
                    // Tudo é feito na topologia, com a Processor API.
                }
            });
        };
    }

    /** O padrão encerra o monitor na primeira exceção, por exemplo com o Kafka reiniciando no meio de uma partida. */
    public static StreamThreadExceptionResponse reiniciar(Throwable erro) {
        LOG.error("monitor de prazo falhou e será reiniciado", erro);
        return StreamThreadExceptionResponse.REPLACE_THREAD;
    }

    /** Sem isto, o monitor poderia parar e a aplicação continuaria se dizendo saudável. */
    @Bean
    HealthIndicator monitorDePrazo(StreamsBuilderFactoryBean fabrica) {
        return () -> {
            KafkaStreams.State estado = fabrica.getKafkaStreams() == null ? null : fabrica.getKafkaStreams().state();
            boolean parado = estado == null || estado.hasStartedOrFinishedShuttingDown();
            return (parado ? Health.down() : Health.up()).withDetail("estado", String.valueOf(estado)).build();
        };
    }
}
