package miranda.envios.outbox.integracao;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import miranda.contratos.EventoPublicado;
import miranda.envios.outbox.dominio.Pendente;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.KafkaException;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

@Component
public class PublicadorKafka {

    private static final Logger LOG = LoggerFactory.getLogger(PublicadorKafka.class);

    private final KafkaTemplate<String, String> kafka;

    public PublicadorKafka(KafkaTemplate<String, String> kafka) {
        this.kafka = kafka;
    }

    /** Só volta depois da resposta do broker a cada mensagem. Devolve as que podem ser marcadas como publicadas. */
    public List<Pendente> publicar(List<Pendente> pendentes) {
        List<CompletableFuture<?>> envios = new ArrayList<>(pendentes.size());
        try {
            for (Pendente p : pendentes) {
                envios.add(kafka.send(mensagem(p.evento())));
            }
        } catch (KafkaException e) {
            LOG.warn("Kafka indisponível, outbox aguarda: {}", e.getMostSpecificCause().toString());
        }
        kafka.flush();
        List<Pendente> confirmados = new ArrayList<>();
        Set<String> interrompidos = new HashSet<>();
        for (int i = 0; i < envios.size(); i++) {
            Pendente p = pendentes.get(i);
            try {
                envios.get(i).join();
                // Depois de uma falha, os seguintes do mesmo envio saem de novo, para a ordem final ficar certa.
                if (!interrompidos.contains(p.evento().envioId())) {
                    confirmados.add(p);
                }
            } catch (CompletionException e) {
                if (interrompidos.isEmpty()) {
                    LOG.warn("publicação falhou, outbox tentará de novo: {}", e.getCause().toString());
                }
                interrompidos.add(p.evento().envioId());
            }
        }
        return confirmados;
    }

    private static ProducerRecord<String, String> mensagem(EventoPublicado evento) {
        ProducerRecord<String, String> mensagem = new ProducerRecord<>(EventoPublicado.TOPICO, evento.envioId(), evento.dados());
        evento.cabecalhos().forEach((nome, valor) -> mensagem.headers().add(nome, valor.getBytes(StandardCharsets.UTF_8)));
        return mensagem;
    }
}
