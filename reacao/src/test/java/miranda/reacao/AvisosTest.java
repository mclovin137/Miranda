package miranda.reacao;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.stream.IntStream;
import miranda.contratos.Envio;
import miranda.contratos.EventoPublicado;
import miranda.reacao.aviso.actor.EnviarPendentesActor;
import miranda.reacao.aviso.dao.AvisoDAO;
import miranda.reacao.aviso.dominio.NaoEnviado;
import miranda.reacao.aviso.rotina.AvisoRotina;
import miranda.reacao.aviso.service.AvisoService;
import miranda.reacao.configuracao.Configuracao;
import miranda.reacao.configuracao.Mensageria;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.streams.errors.StreamsUncaughtExceptionHandler.StreamThreadExceptionResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.kafka.config.StreamsBuilderFactoryBean;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.test.EmbeddedKafkaKraftBroker;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT, properties = "miranda.agendamentos=false")
class AvisosTest {
    private static final String TOKEN = "token-interno-de-teste-com-32-caracteres";
    private static final EmbeddedPostgres PG;
    private static final EmbeddedKafkaKraftBroker KAFKA = new EmbeddedKafkaKraftBroker(1, 3, EventoPublicado.TOPICO);
    private static final HttpClient HTTP = HttpClient.newHttpClient();

    static {
        try {
            PG = EmbeddedPostgres.start();
        } catch (IOException e) {
            throw new ExceptionInInitializerError(e);
        }
        KAFKA.afterPropertiesSet();
    }

    @Autowired JdbcClient jdbc;
    @Autowired KafkaTemplate<String, String> kafka;
    @Autowired EnviarPendentesActor enviador;
    @Autowired AvisoDAO avisos;
    @Autowired AvisoService regra;
    @Autowired Configuracao configuracao;
    @Autowired StreamsBuilderFactoryBean monitor;
    @Value("${local.server.port}") int porta;

    @DynamicPropertySource
    static void propriedades(DynamicPropertyRegistry r) {
        r.add("spring.datasource.url", () -> PG.getJdbcUrl("postgres", "postgres"));
        r.add("spring.datasource.username", () -> "postgres");
        r.add("spring.kafka.bootstrap-servers", KAFKA::getBrokersAsString);
        r.add("miranda.repeticao.espera-ms", () -> "200");
        r.add("MIRANDA_ESTADO_DIR", () -> "target/streams-avisos-" + System.nanoTime());
        r.add("miranda.prazo.verificacao", () -> "200ms");
        r.add("MIRANDA_TOKEN_INTERNO", () -> TOKEN);
    }

    @BeforeEach
    void limpar() {
        jdbc.sql("truncate alerta_prazo, inbox, aviso, mensagem_simulada, evento_ilegivel restart identity").update();
    }

    /** Aceite da etapa 4, sem as outras aplicações. */
    @Test
    void eventoRepetidoGeraUmAvisoSo() {
        EventoPublicado saiu = evento("SaiuParaEntrega", false);
        IntStream.range(0, 20).forEach(i -> publicar(saiu));
        publicar(evento("SaiuParaEntrega", true));
        publicar(evento("EmTransito", false));
        publicar(evento("Entregue", false));
        kafka.flush();
        await().atMost(Duration.ofSeconds(30)).until(() -> contar("inbox") == 4);
        assertThat(contar("aviso")).isEqualTo(2);
        enviador.executar();
        enviador.executar();
        assertThat(jdbc.sql("select texto from mensagem_simulada order by id").query(String.class).list())
                .containsExactlyInAnyOrder("Sua encomenda E1 saiu para entrega.", "Sua encomenda E1 foi entregue.");
        assertThat(get("/api/avisos?envio=E1", null).body()).contains("\"situacao\":\"ENVIADO\"").doesNotContain("encomenda");
    }

    @Test
    void falhaPassageiraDoBancoNaoPerdeOAviso() {
        jdbc.sql("alter table inbox rename to inbox_fora").update();
        try {
            publicar(evento("Entregue", false));
            kafka.flush();
            await().pollDelay(Duration.ofMillis(300)).until(() -> true);
        } finally {
            jdbc.sql("alter table inbox_fora rename to inbox").update();
        }
        await().atMost(Duration.ofSeconds(30)).until(() -> contar("aviso") == 1);
    }

    @Test
    void mensagemInvalidaFicaGuardada() {
        kafka.send(EventoPublicado.TOPICO, "E1", "sem cabeçalhos");
        await().atMost(Duration.ofSeconds(30)).until(() -> contar("evento_ilegivel") == 1);
        assertThat(contar("aviso")).isZero();
    }

    @Test
    void avisoInterrompidoVaiParaRevisaoESoVoltaPorDecisao() {
        long id = pendente();
        jdbc.sql("update aviso set situacao = 'ENVIANDO', atualizado_em = now() - interval '3 minutes'").update();
        enviador.executar();
        assertThat(situacao(id)).isEqualTo("REVISAO");
        assertThat(contar("mensagem_simulada")).isZero();

        assertThat(post("/interno/avisos/" + id + "/reenviar", "errado")).isEqualTo(401);
        assertThat(get("/interno/avisos/revisao", "errado").statusCode()).isEqualTo(401);
        assertThat(get("/interno/avisos/revisao", TOKEN).body()).contains("o processo caiu durante o envio");
        assertThat(post("/interno/avisos/" + id + "/reenviar", TOKEN)).isEqualTo(202);
        assertThat(post("/interno/avisos/" + id + "/reenviar", TOKEN)).isEqualTo(409);
        enviador.executar();
        assertThat(situacao(id)).isEqualTo("ENVIADO");
        assertThat(contar("mensagem_simulada")).isEqualTo(1);
    }

    @Test
    void soRepeteQuandoOCanalGaranteQueNaoSaiu() {
        long id = pendente();
        EnviarPendentesActor recusa = new EnviarPendentesActor(avisos, regra, (a, texto) -> { throw new NaoEnviado("fora do ar"); }, configuracao);
        for (int i = 1; i <= 5; i++) {
            assertThat(situacao(id)).isEqualTo("PENDENTE");
            assertThat(recusa.executar()).isEqualTo(1);
            assertThat(recusa.executar()).as("espera antes de tentar de novo").isZero();
            jdbc.sql("update aviso set disponivel_em = now()").update();
        }
        assertThat(situacao(id)).isEqualTo("REVISAO");

        long outro = pendente();
        new EnviarPendentesActor(avisos, regra, (a, texto) -> { throw new IllegalStateException("conexão caiu"); }, configuracao).executar();
        assertThat(situacao(outro)).isEqualTo("REVISAO");
    }

    @Test
    void enviadoresSimultaneosNaoRepetemAviso() {
        IntStream.range(0, 200).forEach(i -> pendente());
        CompletableFuture<?>[] tarefas = IntStream.range(0, 4)
                .mapToObj(i -> CompletableFuture.runAsync(() -> enviador.executar())).toArray(CompletableFuture<?>[]::new);
        CompletableFuture.allOf(tarefas).join();
        assertThat(contar("mensagem_simulada")).isEqualTo(200);
        assertThat(contar("(select distinct aviso_id from mensagem_simulada) x")).isEqualTo(200);
    }

    @Test
    void envioParadoGeraUmAlertaGuardado() {
        EventoPublicado parado = evento("SaiuParaEntrega", false, "PARADO", Instant.now().minus(Duration.ofHours(7)));
        publicar(parado);
        publicar(evento("SaiuParaEntrega", false, "EM-DIA", Instant.now()));
        await().atMost(Duration.ofSeconds(60)).until(() -> contar("alerta_prazo") == 1);
        publicar(parado);
        await().pollDelay(Duration.ofSeconds(2)).until(() -> true);
        assertThat(jdbc.sql("select envio_id || status from alerta_prazo").query(String.class).list()).containsExactly("PARADOSAIU_PARA_ENTREGA");
        assertThat(get("/api/alertas?envio=PARADO", null).body()).contains("SAIU_PARA_ENTREGA");
    }

    @Test
    void monitorParadoDerrubaASaude() {
        assertThat(Mensageria.reiniciar(new IllegalStateException("teste")))
                .isEqualTo(StreamThreadExceptionResponse.REPLACE_THREAD);
        await().atMost(Duration.ofSeconds(30)).until(() -> get("/actuator/health", null).statusCode() == 200);
        monitor.stop();
        try {
            assertThat(get("/actuator/health", null).statusCode()).isEqualTo(503);
        } finally {
            monitor.start();
        }
        await().atMost(Duration.ofSeconds(30)).until(() -> get("/actuator/health", null).statusCode() == 200);
    }

    @Test
    void agendamentoEnviaEConfiguracaoProtegeOToken() {
        long id = pendente();
        new AvisoRotina(enviador).enviarAvisos();
        assertThat(situacao(id)).isEqualTo("ENVIADO");
        assertThat(configuracao.toString()).doesNotContain(TOKEN);
        assertThatThrownBy(() -> new Configuracao("curto", null, null)).isInstanceOf(IllegalArgumentException.class);
    }

    private long pendente() {
        return jdbc.sql("insert into aviso (evento_id, canal, envio_id, tipo) values (?, 'simulado', 'E1', 'miranda.envio.Entregue') returning id")
                .param(UUID.randomUUID()).query(Long.class).single();
    }

    private static EventoPublicado evento(String tipo, boolean tardio) {
        return evento(tipo, tardio, "E1", Instant.now());
    }

    private static EventoPublicado evento(String tipo, boolean tardio, String envioId, Instant quando) {
        return new EventoPublicado(UUID.randomUUID(), "/transportadoras/veloz", "miranda.envio." + tipo, envioId, quando, 2, tardio,
                Envio.Status.SAIU_PARA_ENTREGA, 0, null, "{\"envioId\":\"E1\"}");
    }

    private void publicar(EventoPublicado e) {
        ProducerRecord<String, String> m = new ProducerRecord<>(EventoPublicado.TOPICO, e.envioId(), e.dados());
        for (Map.Entry<String, String> c : e.cabecalhos().entrySet()) {
            m.headers().add(c.getKey(), c.getValue().getBytes(StandardCharsets.UTF_8));
        }
        kafka.send(m);
    }

    private String situacao(long id) { return jdbc.sql("select situacao from aviso where id = ?").param(id).query(String.class).single(); }

    private long contar(String tabela) { return jdbc.sql("select count(*) from " + tabela).query(Long.class).single(); }

    private HttpResponse<String> get(String caminho, String token) { return enviar(caminho, token, "GET"); }

    private int post(String caminho, String token) { return enviar(caminho, token, "POST").statusCode(); }

    private HttpResponse<String> enviar(String caminho, String token, String metodo) {
        try {
            return HTTP.send(HttpRequest.newBuilder(URI.create("http://localhost:" + porta + caminho))
                    .header("Authorization", "Bearer " + token).method(metodo, HttpRequest.BodyPublishers.noBody()).build(),
                    HttpResponse.BodyHandlers.ofString());
        } catch (IOException | InterruptedException e) {
            throw new IllegalStateException(e);
        }
    }

    @Test
    void recusaMantemOStatusQuandoQuemChamaNaoAceitaJson() throws Exception {
        HttpResponse<String> r = HTTP.send(HttpRequest.newBuilder(URI.create("http://localhost:" + porta + "/interno/avisos/revisao"))
                .header("Accept", "text/plain").GET().build(), HttpResponse.BodyHandlers.ofString());
        assertThat(r.statusCode()).isEqualTo(401);
        assertThat(r.headers().firstValue("Content-Type")).hasValue("application/json");
    }
}
