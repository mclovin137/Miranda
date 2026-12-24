package miranda.reacao;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import miranda.contratos.Envio.Status;
import miranda.contratos.EventoPublicado;
import org.apache.kafka.common.header.Header;
import org.apache.kafka.common.serialization.Serdes;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.apache.kafka.common.serialization.StringSerializer;
import org.apache.kafka.streams.KeyValue;
import org.apache.kafka.streams.Topology;
import org.apache.kafka.streams.processor.PunctuationType;
import org.apache.kafka.streams.processor.api.Processor;
import org.apache.kafka.streams.processor.api.ProcessorContext;
import org.apache.kafka.streams.processor.api.Record;
import org.apache.kafka.streams.state.KeyValueIterator;
import org.apache.kafka.streams.state.KeyValueStore;
import org.apache.kafka.streams.state.Stores;
import tools.jackson.databind.json.JsonMapper;

/**
 * Guarda a última etapa de cada envio e alerta quem passou do limite. Mede pelo instante do fato. O resultado é o
 * mesmo com fatos repetidos ou fora de ordem, e equivale à consulta em docs/monitor-de-prazo.sql.
 */
final class MonitorDePrazo {
    static final String TOPICO_DE_ALERTAS = "miranda.alertas";
    static final String ESTADO = "ultima-etapa";
    private static final JsonMapper JSON = JsonMapper.builder().build();

    /** {@code desde}: último fato da transportadora que mudou o estado. {@code alertado}: valor de desde já avisado. */
    record UltimaEtapa(Status status, long versao, Instant desde, Instant alertado, Instant finalizadoEm) {
        UltimaEtapa com(EventoPublicado e, Instant agora) {
            boolean moveRelogio = !e.tardio() && e.origem().startsWith("/transportadoras/");
            Instant novoDesde = moveRelogio && (desde == null || e.ocorridoEm().isAfter(desde)) ? e.ocorridoEm() : desde;
            Status novoStatus = e.versao() > versao ? e.status() : status;
            Instant fim = finalizadoEm == null && novoStatus.finalizado() ? agora : finalizadoEm;
            return new UltimaEtapa(novoStatus, Math.max(versao, e.versao()), novoDesde, alertado, fim);
        }
    }

    record Alerta(String envioId, Status status, Instant desde) {}

    private MonitorDePrazo() {}

    static void acrescentar(Topology t, Configuracao.Prazo config) {
        t.addSource("envios", new StringDeserializer(), new StringDeserializer(), EventoPublicado.TOPICO);
        t.addProcessor("prazo", () -> new Verificador(config), "envios");
        // Em memória, refeito pelo tópico de changelog. São poucos bytes por envio, e o RocksDB exigiria código nativo no disco.
        t.addStateStore(Stores.keyValueStoreBuilder(Stores.inMemoryKeyValueStore(ESTADO), Serdes.String(), Serdes.String()), "prazo");
        t.addSink("alertas", TOPICO_DE_ALERTAS, new StringSerializer(), new StringSerializer(), "prazo");
    }

    static Alerta lerAlerta(String json) {
        return JSON.readValue(json, Alerta.class);
    }

    private static final class Verificador implements Processor<String, String, String, String> {
        private final Configuracao.Prazo config;
        private ProcessorContext<String, String> contexto;
        private KeyValueStore<String, String> estado;

        Verificador(Configuracao.Prazo config) {
            this.config = config;
        }

        @Override
        public void init(ProcessorContext<String, String> contexto) {
            this.contexto = contexto;
            this.estado = contexto.getStateStore(ESTADO);
            contexto.schedule(config.verificacao(), PunctuationType.WALL_CLOCK_TIME, this::verificar);
        }

        @Override
        public void process(Record<String, String> mensagem) {
            EventoPublicado evento;
            try {
                evento = EventoPublicado.de(cabecalhos(mensagem), mensagem.value());
            } catch (IllegalArgumentException e) {
                return; // o Notificador lê o mesmo tópico e guarda a mensagem ilegível
            }
            String salvo = estado.get(evento.envioId());
            UltimaEtapa atual = salvo == null ? new UltimaEtapa(Status.CRIADO, 0, null, null, null) : JSON.readValue(salvo, UltimaEtapa.class);
            UltimaEtapa nova = atual.com(evento, Instant.ofEpochMilli(contexto.currentSystemTimeMs()));
            if (!nova.equals(atual)) {
                estado.put(evento.envioId(), JSON.writeValueAsString(nova));
            }
        }

        private void verificar(long agoraMs) {
            Instant agora = Instant.ofEpochMilli(agoraMs);
            try (KeyValueIterator<String, String> todos = estado.all()) {
                while (todos.hasNext()) {
                    KeyValue<String, String> item = todos.next();
                    UltimaEtapa e = JSON.readValue(item.value, UltimaEtapa.class);
                    if (e.finalizadoEm() != null) {
                        // Fica marcado por um tempo: sem isso, um fato atrasado recriaria o envio como se estivesse ativo.
                        if (e.finalizadoEm().plus(config.guardarFinalizados()).isBefore(agora)) {
                            estado.delete(item.key);
                        }
                        continue;
                    }
                    Duration limite = config.limites().get(e.status());
                    if (limite != null && e.desde() != null && !e.desde().equals(e.alertado()) && e.desde().plus(limite).isBefore(agora)) {
                        contexto.forward(new Record<>(item.key, JSON.writeValueAsString(new Alerta(item.key, e.status(), e.desde())), agoraMs));
                        estado.put(item.key, JSON.writeValueAsString(
                                new UltimaEtapa(e.status(), e.versao(), e.desde(), e.desde(), null)));
                    }
                }
            }
        }

        private static Map<String, String> cabecalhos(Record<String, String> mensagem) {
            Map<String, String> c = new LinkedHashMap<>();
            for (Header h : mensagem.headers()) {
                c.put(h.key(), h.value() == null ? "" : new String(h.value(), StandardCharsets.UTF_8));
            }
            return c;
        }
    }
}
