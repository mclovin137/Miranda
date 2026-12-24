package miranda.envios;

import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import miranda.contratos.Envio;
import miranda.contratos.EventoPublicado;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.kafka.KafkaException;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Lê a outbox em ordem e publica. Marca como publicado só depois da confirmação do broker: uma queda entre as
 * duas coisas repete a mensagem, nunca a perde. Quem consome descarta a repetição.
 */
@Component
class PublicadorDaOutbox {
    private static final Logger LOG = LoggerFactory.getLogger(PublicadorDaOutbox.class);
    private static final long TRAVA = 0x4d_49_52_02L;

    private record Pendente(long sequencia, EventoPublicado evento) {}

    private final JdbcClient jdbc;
    private final TransactionTemplate transacao;
    private final KafkaTemplate<String, String> kafka;
    private final int lote;

    PublicadorDaOutbox(JdbcClient jdbc, TransactionTemplate transacao, KafkaTemplate<String, String> kafka,
                       @Value("${miranda.outbox.lote}") int lote) {
        this.jdbc = jdbc;
        this.transacao = transacao;
        this.kafka = kafka;
        this.lote = lote;
    }

    /** @return quantos eventos foram publicados; para na primeira falha e deixa o resto para a próxima chamada */
    int publicarPendentes() {
        int total = 0;
        boolean continuar = true;
        while (continuar) {
            int[] publicados = {0, 0};
            transacao.executeWithoutResult(t -> {
                List<Pendente> pendentes = proximos();
                publicados[0] = publicar(pendentes);
                publicados[1] = pendentes.size();
            });
            total += publicados[0];
            continuar = publicados[1] == lote && publicados[0] == lote;
        }
        return total;
    }

    private List<Pendente> proximos() {
        if (!jdbc.sql("select pg_try_advisory_xact_lock(?)").param(TRAVA).query(Boolean.class).single()) {
            return List.of();
        }
        return jdbc.sql("""
                select sequencia, id, aggregateid, type, source, ocorrido_em, traceparent, payload::text as payload,
                       versao, tardio, status, tentativas
                from outbox where publicado_em is null order by sequencia limit ?""")
                .param(lote)
                .query((rs, i) -> new Pendente(rs.getLong("sequencia"), new EventoPublicado(rs.getObject("id", UUID.class),
                        rs.getString("source"), rs.getString("type"), rs.getString("aggregateid"),
                        rs.getObject("ocorrido_em", OffsetDateTime.class).toInstant(), rs.getLong("versao"), rs.getBoolean("tardio"),
                        Envio.Status.valueOf(rs.getString("status")), rs.getInt("tentativas"), rs.getString("traceparent"),
                        rs.getString("payload"))))
                .list();
    }

    private int publicar(List<Pendente> pendentes) {
        List<CompletableFuture<?>> envios = new ArrayList<>(pendentes.size());
        try {
            for (Pendente p : pendentes) {
                envios.add(kafka.send(mensagem(p.evento())));
            }
        } catch (KafkaException e) {
            LOG.warn("Kafka indisponível, outbox aguarda: {}", e.getMostSpecificCause().toString());
        }
        kafka.flush();
        List<Long> confirmados = new ArrayList<>();
        Set<String> interrompidos = new HashSet<>();
        for (int i = 0; i < envios.size(); i++) {
            Pendente p = pendentes.get(i);
            try {
                envios.get(i).join();
                // Depois de uma falha, os seguintes do mesmo envio saem de novo, para a ordem final ficar certa.
                if (!interrompidos.contains(p.evento().envioId())) {
                    confirmados.add(p.sequencia());
                }
            } catch (CompletionException e) {
                if (interrompidos.isEmpty()) {
                    LOG.warn("publicação falhou, outbox tentará de novo: {}", e.getCause().toString());
                }
                interrompidos.add(p.evento().envioId());
            }
        }
        if (!confirmados.isEmpty()) {
            jdbc.sql("update outbox set publicado_em = now() where sequencia = any(?)")
                    .param(confirmados.toArray(Long[]::new)).update();
        }
        return confirmados.size();
    }

    static ProducerRecord<String, String> mensagem(EventoPublicado evento) {
        ProducerRecord<String, String> mensagem = new ProducerRecord<>(EventoPublicado.TOPICO, evento.envioId(), evento.dados());
        evento.cabecalhos().forEach((nome, valor) -> mensagem.headers().add(nome, valor.getBytes(StandardCharsets.UTF_8)));
        return mensagem;
    }
}
