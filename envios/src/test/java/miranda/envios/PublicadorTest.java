package miranda.envios;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import miranda.contratos.EventoPublicado;
import miranda.envios.historico.dao.HistoricoDAO;
import miranda.envios.outbox.actor.PublicarPendentesActor;
import miranda.envios.outbox.dao.OutboxDAO;
import miranda.envios.outbox.integracao.PublicadorKafka;
import miranda.simulador.Simulador;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.transaction.support.TransactionTemplate;

class PublicadorTest extends BaseDeTeste {
    @Autowired PublicarPendentesActor publicador;
    @Autowired OutboxDAO outbox;
    @Autowired HistoricoDAO historico;
    @Autowired TransactionTemplate transacao;

    @Test
    void publicaCadaFatoUmaVezNaOrdemDoEnvio() {
        List<Simulador.Chamada> lote = new Simulador(new Simulador.Config(11, 15, 0.2, 0.1, 0.1)).gerar();
        cadastrar(lote);
        lote.forEach(c -> webhook(c.transportadora(), c.corpo()));
        processador.processarPendentes();
        long fatos = contar("envio_evento");
        assertThat(publicador.executar()).isEqualTo((int) fatos);
        assertThat(publicador.executar()).isZero();

        Map<String, List<EventoPublicado>> porEnvio = new HashMap<>();
        consumir((int) fatos).forEach(e -> porEnvio.computeIfAbsent(e.envioId(), k -> new java.util.ArrayList<>()).add(e));
        porEnvio.forEach((id, eventos) -> assertThat(eventos).as(id).isEqualTo(historico.listar(id)));
    }

    @Test
    @SuppressWarnings("unchecked")
    void falhaNoMeioNaoMarcaOQueNaoFoiConfirmado() {
        cadastrar("A", "veloz");
        cadastrar("B", "veloz");
        for (int i = 1; i <= 2; i++) {
            webhook("veloz", "{\"id\":\"%d\",\"shipment\":\"A\",\"status\":\"IN_TRANSIT\",\"at\":\"2026-01-05T1%d:00:00Z\"}".formatted(i, i));
        }
        processador.processarPendentes(); // outbox: A1, B1, A2, A3
        KafkaTemplate<String, String> kafka = mock(KafkaTemplate.class);
        int[] n = {0};
        when(kafka.send(any(ProducerRecord.class))).thenAnswer(x -> ++n[0] == 3
                ? CompletableFuture.failedFuture(new IllegalStateException("broker caiu")) : CompletableFuture.completedFuture(null));
        assertThat(new PublicarPendentesActor(outbox, new PublicadorKafka(kafka), transacao, 500).executar()).isEqualTo(2);
        assertThat(jdbc.sql("select aggregateid || versao from outbox where publicado_em is null order by sequencia")
                .query(String.class).list()).containsExactly("A2", "A3");
    }

    @Test
    void historicoCompletoSaiPaginado() {
        cadastrar("A", "veloz");
        cadastrar("B", "veloz");
        String primeira = interno("GET", "/interno/historico?limite=1", null).body();
        assertThat(primeira).contains("\"posicao\":1", "\"A\"").doesNotContain("\"B\"");
        assertThat(interno("GET", "/interno/historico?apos=1", null).body()).contains("\"B\"").doesNotContain("\"A\"");
        assertThat(interno("GET", "/interno/historico?apos=2", null).body()).isEqualTo("[]");
    }

    private static List<EventoPublicado> consumir(int quantos) {
        Map<String, Object> config = Map.of("bootstrap.servers", KAFKA.getBrokersAsString(), "group.id", UUID.randomUUID().toString(),
                "auto.offset.reset", "earliest");
        List<EventoPublicado> eventos = new java.util.ArrayList<>();
        try (KafkaConsumer<String, String> consumidor = new KafkaConsumer<>(config, new StringDeserializer(), new StringDeserializer())) {
            consumidor.subscribe(List.of(EventoPublicado.TOPICO));
            long limite = System.nanoTime() + Duration.ofSeconds(20).toNanos();
            while (eventos.size() < quantos && System.nanoTime() < limite) {
                for (ConsumerRecord<String, String> r : consumidor.poll(Duration.ofMillis(200))) {
                    Map<String, String> c = new LinkedHashMap<>();
                    r.headers().forEach(h -> c.put(h.key(), new String(h.value(), StandardCharsets.UTF_8)));
                    EventoPublicado e = EventoPublicado.de(c, r.value());
                    if (e.envioId().startsWith("ENV-")) {
                        eventos.add(e);
                    }
                }
            }
        }
        assertThat(eventos).hasSize(quantos);
        return eventos;
    }
}
