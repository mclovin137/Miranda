package miranda.reacao;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import miranda.contratos.EventoPublicado;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.kafka.annotation.BackOff;
import org.springframework.kafka.annotation.DltHandler;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.annotation.RetryableTopic;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Transforma fatos em avisos pendentes. O id do evento e o aviso entram na mesma transação, então repetição não gera
 * aviso novo. As novas tentativas usam tópicos separados: aviso não depende de ordem, e um erro não segura os demais.
 */
@Component
class Notificador {
    private static final Logger LOG = LoggerFactory.getLogger(Notificador.class);
    private static final Set<String> AVISA = Set.of("miranda.envio.SaiuParaEntrega", "miranda.envio.Ocorrencia",
            "miranda.envio.Entregue", "miranda.envio.DevolucaoSolicitada");

    private final JdbcClient jdbc;

    Notificador(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @RetryableTopic(attempts = "4", backOff = @BackOff(delayString = "${miranda.repeticao.espera-ms}", multiplier = 3),
            exclude = IllegalArgumentException.class, replicationFactor = "${miranda.kafka.replicas}", numPartitions = "3")
    @KafkaListener(topics = EventoPublicado.TOPICO, groupId = "notificador")
    @Transactional
    public void receber(ConsumerRecord<String, String> mensagem) {
        EventoPublicado evento = EventoPublicado.de(cabecalhos(mensagem), mensagem.value());
        int novo = jdbc.sql("insert into inbox (consumidor, evento_id) values ('notificador', ?) on conflict do nothing")
                .param(evento.id()).update();
        // "Saiu para entrega" que chega depois da entrega só confundiria quem recebe.
        if (novo == 0 || evento.tardio() || !AVISA.contains(evento.tipo())) {
            return;
        }
        jdbc.sql("insert into aviso (evento_id, canal, envio_id, tipo) values (?, ?, ?, ?) on conflict do nothing")
                .params(evento.id(), CanalSimulado.NOME, evento.envioId(), evento.tipo()).update();
    }

    @DltHandler
    void esgotou(ConsumerRecord<String, String> mensagem) {
        LOG.error("evento {} não pôde virar aviso", mensagem.key());
        jdbc.sql("insert into evento_ilegivel (chave, cabecalhos, corpo) values (?, ?, ?)")
                .params(mensagem.key(), cabecalhos(mensagem).entrySet().stream().filter(c -> c.getKey().startsWith("ce_")).toList().toString()
                        .replace('\0', '?'), mensagem.value() == null ? null : mensagem.value().replace('\0', '?')).update();
    }

    static Map<String, String> cabecalhos(ConsumerRecord<?, ?> mensagem) {
        Map<String, String> c = new LinkedHashMap<>();
        mensagem.headers().forEach(h -> c.put(h.key(), h.value() == null ? "" : new String(h.value(), StandardCharsets.UTF_8)));
        return c;
    }
}
