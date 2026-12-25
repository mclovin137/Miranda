package miranda.envios;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.IntStream;
import miranda.contratos.Envio;
import miranda.contratos.EventoPublicado;
import miranda.envios.historico.dao.HistoricoDAO;
import miranda.simulador.Simulador;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class HistoricoTest extends BaseDeTeste {
    private static final String DE_FORA = "envio_evento where origem like '/transportadoras/%'";

    @Autowired HistoricoDAO historico;

    /** Aceite da etapa 1. O lote já vem com repetidos, atrasados e trocados; o envio é feito por HTTP. */
    @Test
    void mesmoLoteCemVezesGeraUmUnicoHistorico() {
        List<Simulador.Chamada> lote = new Simulador(new Simulador.Config(42, 20, 0.10, 0.10, 0.10)).gerar();
        assertThat(lote).extracting(Simulador.Chamada::transportadora).contains("veloz", "rotasul");
        cadastrar(lote);
        lote.forEach(c -> webhook(c.transportadora(), c.corpo()));
        processador.processarPendentes();
        String primeira = retrato();
        long distintos = lote.stream().filter(c -> !c.repetido()).count();
        assertThat(contar(DE_FORA)).isEqualTo(distintos);

        // Um corpo com o lote inteiro por transportadora, 99 vezes.
        for (int i = 0; i < 99; i++) {
            for (String t : List.of("veloz", "rotasul")) {
                webhook(t, lote.stream().filter(c -> c.transportadora().equals(t)).map(Simulador.Chamada::corpo).toList().toString()
                        + " ".repeat(i)); // corpo diferente: passa pela proteção de repetição e testa o evento_id
            }
        }
        processador.processarPendentes();
        assertThat(retrato()).isEqualTo(primeira);
        assertThat(contar("evento_bruto where situacao = 'PENDENTE'")).isZero();
        assertThat(contar("evento_revisao")).isZero();
        assertThat(contar("evento_bruto where situacao = 'REPETIDO'")).isGreaterThanOrEqualTo(198);
    }

    @Test
    void estadoGravadoEhODaReconstrucao() {
        List<Simulador.Chamada> lote = new Simulador(new Simulador.Config(7, 40, 0.2, 0.3, 0.3)).gerar();
        cadastrar(lote);
        lote.forEach(c -> webhook(c.transportadora(), c.corpo()));
        processador.processarPendentes();
        for (String id : jdbc.sql("select id from envio").query(String.class).list()) {
            List<EventoPublicado> h = historico.listar(id);
            Envio envio = Envio.reconstruir(id, h.stream().map(EventoPublicado::evento).toList());
            assertThat(h.getLast().status()).isEqualTo(envio.status());
            assertThat(h.getLast().versao()).isEqualTo(h.size());
            assertThat(envio.status().finalizado()).as(id).isTrue();
        }
        assertThat(contar("envio_evento where tardio")).isPositive();
    }

    @Test
    void processadoresSimultaneosNaoDuplicamNemPerdem() throws Exception {
        List<Simulador.Chamada> lote = new Simulador(new Simulador.Config(9, 20, 0.2, 0.1, 0.1)).gerar();
        cadastrar(lote);
        try (ExecutorService pool = Executors.newFixedThreadPool(6)) {
            List<Callable<Integer>> tarefas = new java.util.ArrayList<>();
            IntStream.range(0, 4).forEach(k -> tarefas.add(() -> {
                for (int i = k; i < lote.size(); i += 4) {
                    webhook(lote.get(i).transportadora(), lote.get(i).corpo());
                    processador.processarPendentes();
                }
                return 0;
            }));
            for (Future<Integer> f : pool.invokeAll(tarefas)) {
                f.get();
            }
        }
        processador.processarPendentes();
        assertThat(contar("evento_bruto where situacao = 'PENDENTE'")).isZero();
        assertThat(contar(DE_FORA)).isEqualTo(lote.stream().filter(c -> !c.repetido()).count());
        assertThat(contar("(select envio_id from envio_evento group by envio_id having max(versao) <> count(*)) x")).isZero();
    }

    @Test
    void oQueNaoPodeSerAplicadoVaiParaRevisaoSemPerderOResto() {
        cadastrar("V1", "veloz");
        cadastrar("R1", "rotasul");
        webhook("veloz", """
                [{"id":"1","shipment":"V1","status":"PICKED_UP","at":"2026-01-05T12:00:00Z"},
                 {"id":"2","shipment":"NAO-EXISTE","status":"PICKED_UP","at":"2026-01-05T12:00:00Z"},
                 {"id":"3","shipment":"R1","status":"DELIVERED","at":"2026-01-05T12:00:00Z"},
                 {"id":"4","shipment":"V1","status":"TELEPORTED","at":"2026-01-05T12:00:00Z"},
                 {"id":"5","shipment":"V1","status":"IN_TRANSIT","at":"ontem"},
                 {"id":"6","shipment":"V1","status":"IN_TRANSIT","at":"2999-01-01T00:00:00Z"}]""");
        webhook("rotasul", "isto não é json");
        processador.processarPendentes();
        assertThat(jdbc.sql("select motivo from evento_revisao order by id").query(String.class).list()).containsExactly(
                "ENVIO_DESCONHECIDO", "ENVIO_DESCONHECIDO", "CODIGO_DESCONHECIDO", "FORMATO_INVALIDO", "HORARIO_FUTURO", "FORMATO_INVALIDO");
        assertThat(historico.listar("V1")).hasSize(2);
        assertThat(historico.listar("R1")).as("transportadora não altera envio de outra").hasSize(1);
    }

    @Test
    void eventoSemTradutorNaoTravaAFila() {
        cadastrar("V1", "veloz");
        jdbc.sql("insert into evento_bruto (transportadora, corpo, assinatura, assinado_em) values ('extinta', '', 'x', now())").update();
        webhook("veloz", "{\"id\":\"1\",\"shipment\":\"V1\",\"status\":\"PICKED_UP\",\"at\":\"2026-01-05T12:00:00Z\"}");
        assertThat(processador.processarPendentes()).isEqualTo(2);
        assertThat(jdbc.sql("select motivo from evento_revisao").query(String.class).single()).isEqualTo("ERRO_INTERNO");
        assertThat(historico.listar("V1")).hasSize(2);
    }

    @Test
    void historicoNaoPodeSerAlterado() {
        cadastrar("V1", "veloz");
        assertThatThrownBy(() -> jdbc.sql("update envio_evento set status = 'ENTREGUE'").update()).hasMessageContaining("imutável");
    }

    private String retrato() {
        return jdbc.sql("select string_agg(e::text, E'\\n' order by envio_id, versao) from envio_evento e").query(String.class).single();
    }
}
