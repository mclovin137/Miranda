package miranda.fluxo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import miranda.simulador.Simulador;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;

@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class FluxoIT {
    private static final String ESTADO_EM_ENVIOS = """
            select string_agg(concat_ws('|', envio_id, versao, tipo, tardio, status, extract(epoch from ocorrido_em)), E'\\n'
                              order by envio_id, versao) from envio_evento where envio_id like 'ENV%'""";
    private static final String ESTADO_NO_PAINEL = ESTADO_EM_ENVIOS.replace("envio_evento", "linha_do_tempo");
    private static Ambiente sistema;

    @BeforeAll
    static void subir() throws Exception { sistema = new Ambiente(Map.of(), "envios", "leitura", "reacao"); }

    @AfterAll
    static void descer() throws Exception { sistema.close(); }

    /** Aceite das etapas 2 e 3: quedas no meio da carga não perdem nem duplicam, e a projeção volta idêntica. */
    @Test
    @Order(1) // conta tabelas inteiras
    void quedasNoMeioDaCargaNaoPerdemNemDuplicam() {
        List<Simulador.Chamada> lote = new Simulador(new Simulador.Config(2026, 120, 0.15, 0.10, 0.10)).gerar();
        sistema.cadastrar(lote);
        int quarto = lote.size() / 4;
        for (int i = 0; i < lote.size(); i++) {
            if (i == quarto) {
                sistema.kafka.matar();
            } else if (i == 2 * quarto) {
                assertThat(sistema.kafka.vivo()).isFalse();
                sistema.kafka.iniciar();
            } else if (i == 3 * quarto) {
                sistema.app("leitura").matar();
                sistema.app("envios").matar(); // pode cair com mensagem enviada e ainda não marcada na outbox
                sistema.app("envios").iniciar();
                sistema.app("leitura").iniciar();
                sistema.esperarSaudaveis();
            }
            assertThat(sistema.webhook(lote.get(i))).as("chamada %d", i).isEqualTo(202);
        }
        long recebidos = lote.stream().filter(c -> !c.repetido()).count();
        await().atMost(Duration.ofSeconds(90)).untilAsserted(() -> assertThat(
                sistema.contar("envios", "envio_evento where origem like '/transportadoras/%'")).isEqualTo(recebidos));
        long fatos = sistema.contar("envios", "envio_evento"); // mais os cadastros e os pedidos de devolução da Miranda
        await().atMost(Duration.ofSeconds(90)).untilAsserted(() -> {
            assertThat(sistema.contar("leitura", "linha_do_tempo")).isEqualTo(fatos);
        });
        assertThat(texto("leitura", ESTADO_NO_PAINEL)).isEqualTo(texto("envios", ESTADO_EM_ENVIOS));
        assertThat(sistema.contar("leitura", "evento_ilegivel")).isZero();
        assertThat(sistema.contar("leitura", "painel_envio where status not in ('ENTREGUE', 'DEVOLVIDO')")).isZero();

        // Aceite da etapa 4: um aviso por fato que avisa, apesar das repetições e quedas.
        long avisaveis = sistema.contar("envios", """
                envio_evento where not tardio and tipo in ('miranda.envio.SaiuParaEntrega', 'miranda.envio.Ocorrencia',
                                                           'miranda.envio.Entregue', 'miranda.envio.DevolucaoSolicitada')""");
        await().atMost(Duration.ofSeconds(60)).untilAsserted(() -> {
            assertThat(sistema.contar("reacao", "inbox")).isEqualTo(fatos);
            assertThat(sistema.contar("reacao", "aviso where situacao = 'ENVIADO'")).isEqualTo(avisaveis);
        });
        assertThat(sistema.contar("reacao", "mensagem_simulada")).isEqualTo(avisaveis);

        String painel = texto("leitura", "select string_agg(p::text, E'\\n' order by envio_id) from painel_envio p");
        sistema.db("leitura").sql("truncate painel_envio, linha_do_tempo").update();
        assertThat(sistema.post("leitura", "/interno/reconstruir", "").body()).isEqualTo("{\"fatos\":" + fatos + "}");
        assertThat(texto("leitura", "select string_agg(p::text, E'\\n' order by envio_id) from painel_envio p")).isEqualTo(painel);
        assertThat(texto("leitura", ESTADO_NO_PAINEL)).isEqualTo(texto("envios", ESTADO_EM_ENVIOS));
        assertThat(sistema.contar("reacao", "aviso")).as("reconstruir não envia aviso").isEqualTo(avisaveis);
    }

    /** Aceite da etapa 5: envios parados no meio do caminho, com fatos repetidos, atrasados e trocados. */
    @Test
    @Order(2)
    void alertasBatemComAConsultaSql() throws Exception {
        List<Simulador.Chamada> parados = new Simulador(new Simulador.Config(5, 80, 0.2, 0.3, 0.3)).gerar().stream()
                .filter(c -> !c.corpo().matches(".*(DELIVERED|RETURNED|\"ocorrencia\":[67]0).*"))
                .map(c -> new Simulador.Chamada(c.transportadora(), c.envioId().replace("ENV", "PRZ"), c.cidade(), c.ocorridoEm(),
                        c.corpo().replace("ENV", "PRZ"), c.repetido(), c.atrasado())).toList();
        sistema.cadastrar(parados);
        parados.forEach(c -> assertThat(sistema.webhook(c)).isEqualTo(202));
        String gabarito = Files.readString(Path.of("..", "docs", "monitor-de-prazo.sql")).replace(";", "");
        String linha = "envio_id || '|' || status || '|' || extract(epoch from %s)";
        long fatos = parados.stream().filter(c -> !c.repetido()).count() + 80;
        await().atMost(Duration.ofSeconds(60)).until(() -> sistema.contar("leitura", "linha_do_tempo where envio_id like 'PRZ%'")
                >= fatos && sistema.contar("envios", "outbox where publicado_em is null") == 0);

        List<String> esperados = lista("leitura", "select " + linha.formatted("desde") + " from (" + gabarito + ") g where envio_id like 'PRZ%'");
        assertThat(esperados).hasSizeGreaterThan(20);
        await().atMost(Duration.ofSeconds(60)).untilAsserted(() -> assertThat(lista("reacao",
                "select " + linha.formatted("desde") + " from alerta_prazo where envio_id like 'PRZ%'")).containsAll(esperados));
        // Os fatos são antigos, então etapas intermediárias também podem ter alertado. Nenhum alerta pode ser inventado.
        assertThat(lista("leitura", "select " + linha.formatted("ocorrido_em") + " from linha_do_tempo where not tardio"))
                .containsAll(lista("reacao", "select " + linha.formatted("desde") + " from alerta_prazo"));
    }

    private static List<String> lista(String app, String sql) { return sistema.db(app).sql(sql).query(String.class).list(); }

    private static String texto(String app, String sql) { return sistema.db(app).sql(sql).query(String.class).single(); }
}
