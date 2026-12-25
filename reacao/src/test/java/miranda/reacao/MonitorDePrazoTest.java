package miranda.reacao;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Random;
import java.util.UUID;
import java.util.function.BiConsumer;
import miranda.contratos.Envio;
import miranda.contratos.Envio.Status;
import miranda.contratos.EventoEnvio;
import miranda.contratos.EventoEnvio.ChegouAoCentro;
import miranda.contratos.EventoEnvio.Coletado;
import miranda.contratos.EventoEnvio.EmTransito;
import miranda.contratos.EventoEnvio.Entregue;
import miranda.contratos.EventoEnvio.SaiuParaEntrega;
import miranda.contratos.EventoPublicado;
import miranda.contratos.Eventos;
import miranda.reacao.configuracao.Configuracao;
import miranda.reacao.prazo.dominio.Alerta;
import miranda.reacao.prazo.integracao.MonitorDePrazo;
import org.apache.kafka.common.header.internals.RecordHeaders;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.apache.kafka.common.serialization.StringSerializer;
import org.apache.kafka.streams.TestInputTopic;
import org.apache.kafka.streams.TestOutputTopic;
import org.apache.kafka.streams.Topology;
import org.apache.kafka.streams.TopologyTestDriver;
import org.apache.kafka.streams.test.TestRecord;
import org.junit.jupiter.api.Test;

class MonitorDePrazoTest {
    private static final Instant T0 = Instant.parse("2026-01-05T12:00:00Z");
    private static final Configuracao.Prazo PRAZO = new Configuracao.Prazo(Duration.ofMinutes(1), Duration.ofDays(30),
            Map.of(Status.EM_TRANSITO, Duration.ofHours(24), Status.NO_CENTRO, Duration.ofHours(12), Status.SAIU_PARA_ENTREGA, Duration.ofHours(6)));

    @Test
    void alertaUmaVezPorEtapaParada() {
        rodar((s, relogio) -> {
            s.enviar(historia(new EmTransito("E", T0, null)));
            relogio.accept(Duration.ofHours(24));
            assertThat(s.alertas()).isEmpty();
            relogio.accept(Duration.ofMinutes(2));
            assertThat(s.alertas()).containsExactly(new Alerta("E", Status.EM_TRANSITO, T0));
            relogio.accept(Duration.ofHours(48));
            assertThat(s.alertas()).isEmpty();
        });
    }

    @Test
    void medePeloInstanteDoFatoENaoPelaChegada() {
        rodar((s, relogio) -> {
            relogio.accept(Duration.ofHours(10));
            s.enviar(historia(new SaiuParaEntrega("E", T0))); // chegou agora, mas aconteceu há 10 horas
            relogio.accept(Duration.ofMinutes(1));
            assertThat(s.alertas()).hasSize(1);
        });
    }

    /** O defeito do desenho original: apagar o envio entregue fazia o fato atrasado recriá-lo. */
    @Test
    void fatoAtrasadoDepoisDaEntregaNaoGeraAlerta() {
        rodar((s, relogio) -> {
            s.enviar(historia(new SaiuParaEntrega("E", T0), new Entregue("E", T0.plusSeconds(3600)), new EmTransito("E", T0.minusSeconds(3600), null)));
            relogio.accept(Duration.ofDays(29));
            assertThat(s.alertas()).isEmpty();
            assertThat(s.guardados()).isEqualTo(1);
            relogio.accept(Duration.ofDays(2));
            assertThat(s.guardados()).as("a marca de finalizado expira").isZero();
        });
    }

    @Test
    void repeticaoEOrdemNaoMudamOAlerta() {
        List<EventoPublicado> eventos = new ArrayList<>(historia(new Coletado("E", T0), new EmTransito("E", T0.plusSeconds(3600), null),
                new ChegouAoCentro("E", T0.plusSeconds(7200), null), new EmTransito("E", T0.plusSeconds(1800), null)));
        eventos.addAll(List.copyOf(eventos));
        Random r = new Random(5);
        for (int i = 0; i < 20; i++) {
            Collections.shuffle(eventos, r);
            rodar((s, relogio) -> {
                s.enviar(eventos);
                relogio.accept(Duration.ofHours(20));
                assertThat(s.alertas()).containsExactly(new Alerta("E", Status.NO_CENTRO, T0.plusSeconds(7200)));
            });
        }
    }

    @Test
    void mensagemIlegivelNaoDerrubaOMonitor() {
        rodar((s, relogio) -> {
            s.entrada.pipeInput("E", "sem cabeçalhos");
            s.enviar(historia(new EmTransito("E", T0, null)));
            relogio.accept(Duration.ofHours(25));
            assertThat(s.alertas()).hasSize(1);
        });
    }

    private static List<EventoPublicado> historia(EventoEnvio... fatos) {
        List<EventoPublicado> eventos = new ArrayList<>();
        Envio envio = Envio.novo("E");
        for (EventoEnvio fato : fatos) {
            Envio.Resultado r = envio.aplicar(fato);
            envio = r.envio();
            eventos.add(new EventoPublicado(UUID.randomUUID(), "/transportadoras/veloz", Eventos.tipo(fato), "E", fato.ocorridoEm(),
                    envio.versao(), r.tardio(), envio.status(), envio.tentativas(), null, Eventos.dados(fato)));
        }
        return eventos;
    }

    private record Cenario(TopologyTestDriver motor, TestInputTopic<String, String> entrada, TestOutputTopic<String, String> saida) {
        void enviar(List<EventoPublicado> eventos) {
            for (EventoPublicado e : eventos) {
                RecordHeaders cabecalhos = new RecordHeaders();
                e.cabecalhos().forEach((nome, valor) -> cabecalhos.add(nome, valor.getBytes(StandardCharsets.UTF_8)));
                entrada.pipeInput(new TestRecord<>(e.envioId(), e.dados(), cabecalhos));
            }
        }

        List<Alerta> alertas() {
            return saida.readValuesToList().stream().map(MonitorDePrazo::lerAlerta).toList();
        }

        long guardados() {
            long n = 0;
            try (var todos = motor.getKeyValueStore(MonitorDePrazo.ESTADO).all()) {
                while (todos.hasNext()) {
                    todos.next();
                    n++;
                }
            }
            return n;
        }
    }

    private static void rodar(BiConsumer<Cenario, java.util.function.Consumer<Duration>> teste) {
        Topology topologia = new Topology();
        MonitorDePrazo.acrescentar(topologia, PRAZO);
        Properties config = new Properties();
        config.put("application.id", "teste");
        config.put("bootstrap.servers", "nenhum:1");
        config.put("state.dir", "target/streams-" + UUID.randomUUID());
        try (TopologyTestDriver motor = new TopologyTestDriver(topologia, config, T0)) {
            teste.accept(new Cenario(motor, motor.createInputTopic(EventoPublicado.TOPICO, new StringSerializer(), new StringSerializer()),
                    motor.createOutputTopic(MonitorDePrazo.TOPICO_DE_ALERTAS, new StringDeserializer(), new StringDeserializer())),
                    motor::advanceWallClockTime);
        }
    }
}
