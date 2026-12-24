package miranda.reacao;

import java.time.ZoneOffset;
import miranda.contratos.EventoPublicado;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.streams.StreamsBuilder;
import org.apache.kafka.streams.Topology;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.kafka.annotation.EnableKafkaStreams;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.config.KafkaStreamsInfrastructureCustomizer;
import org.springframework.kafka.config.StreamsBuilderFactoryBeanConfigurer;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.stereotype.Component;

@Configuration
@EnableKafkaStreams
class PrazoConfiguracao {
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
        return fabrica -> fabrica.setInfrastructureCustomizer(new KafkaStreamsInfrastructureCustomizer() {
            @Override
            public void configureTopology(Topology topologia) {
                MonitorDePrazo.acrescentar(topologia, configuracao.prazo());
            }

            @Override
            public void configureBuilder(StreamsBuilder construtor) {
                // Tudo é feito na topologia, com a Processor API.
            }
        });
    }

    @Component
    static class GuardarAlertas {
        private final JdbcClient jdbc;

        GuardarAlertas(JdbcClient jdbc) {
            this.jdbc = jdbc;
        }

        @KafkaListener(topics = MonitorDePrazo.TOPICO_DE_ALERTAS, groupId = "alertas")
        void guardar(String json) {
            MonitorDePrazo.Alerta a = MonitorDePrazo.lerAlerta(json);
            jdbc.sql("insert into alerta_prazo (envio_id, status, desde) values (?, ?, ?) on conflict do nothing")
                    .params(a.envioId(), a.status().name(), a.desde().atOffset(ZoneOffset.UTC)).update();
        }
    }
}
