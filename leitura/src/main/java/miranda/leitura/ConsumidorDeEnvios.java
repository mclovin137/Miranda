package miranda.leitura;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import miranda.contratos.EventoPublicado;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.backoff.ExponentialBackOff;
import tools.jackson.core.JacksonException;

@Component
class ConsumidorDeEnvios {
    private static final Logger LOG = LoggerFactory.getLogger(ConsumidorDeEnvios.class);

    private final Projecao projecao;
    private final Reconstrucao reconstrucao;

    ConsumidorDeEnvios(Projecao projecao, Reconstrucao reconstrucao) {
        this.projecao = projecao;
        this.reconstrucao = reconstrucao;
    }

    @KafkaListener(topics = EventoPublicado.TOPICO, concurrency = "3")
    @Transactional
    public void receber(ConsumerRecord<String, String> mensagem) {
        EventoPublicado evento = EventoPublicado.de(cabecalhos(mensagem), mensagem.value());
        reconstrucao.esperar();
        projecao.aplicar(evento);
    }

    static Map<String, String> cabecalhos(ConsumerRecord<?, ?> mensagem) {
        Map<String, String> c = new LinkedHashMap<>();
        mensagem.headers().forEach(h -> c.put(h.key(), h.value() == null ? "" : new String(h.value(), StandardCharsets.UTF_8)));
        return c;
    }

    @Configuration
    static class Erros {
        /** Igual ao de envios. Quem subir primeiro cria o tópico, e o consumidor já encontra todas as partições. */
        @Bean
        NewTopic topicoDeEnvios(@Value("${miranda.kafka.particoes}") int particoes, @Value("${miranda.kafka.replicas}") int replicas) {
            return TopicBuilder.name(EventoPublicado.TOPICO).partitions(particoes).replicas(replicas).build();
        }

        /** Falha passageira (banco fora) tenta para sempre sem sair da partição, o que mantém a ordem do envio. */
        @Bean
        DefaultErrorHandler tratarErros(JdbcClient jdbc) {
            ExponentialBackOff espera = new ExponentialBackOff(500, 2);
            espera.setMaxInterval(30_000);
            DefaultErrorHandler tratador = new DefaultErrorHandler((mensagem, erro) -> guardar(jdbc, mensagem, erro), espera);
            tratador.addNotRetryableExceptions(IllegalArgumentException.class, JacksonException.class, DataIntegrityViolationException.class);
            return tratador;
        }

        private static void guardar(JdbcClient jdbc, ConsumerRecord<?, ?> m, Exception erro) {
            Throwable causa = erro.getCause() == null ? erro : erro.getCause();
            LOG.error("mensagem ilegível em {}-{}@{}", m.topic(), m.partition(), m.offset(), causa);
            String motivo = String.valueOf(causa);
            jdbc.sql("""
                    insert into evento_ilegivel (topico, particao, posicao, chave, cabecalhos, corpo, erro)
                    values (?, ?, ?, ?, ?, ?, ?) on conflict do nothing""")
                    .params(m.topic(), m.partition(), m.offset(), texto(m.key()), texto(cabecalhos(m)), texto(m.value()),
                            motivo.substring(0, Math.min(500, motivo.length())))
                    .update();
        }

        private static String texto(Object valor) {
            return valor == null ? null : valor.toString().replace('\0', '?');
        }
    }
}
