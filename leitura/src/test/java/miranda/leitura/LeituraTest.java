package miranda.leitura;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;

import com.sun.net.httpserver.HttpServer;
import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.stream.IntStream;
import miranda.contratos.Envio;
import miranda.contratos.EventoEnvio;
import miranda.contratos.EventoEnvio.Coletado;
import miranda.contratos.EventoEnvio.Entregue;
import miranda.contratos.EventoEnvio.Registrado;
import miranda.contratos.EventoEnvio.SaiuParaEntrega;
import miranda.contratos.EventoPublicado;
import miranda.contratos.Eventos;
import miranda.leitura.configuracao.Configuracao;
import miranda.leitura.envio.actor.LimparPainelActor;
import miranda.leitura.envio.actor.ProjetarFatoActor;
import miranda.leitura.envio.actor.ReconstruirPainelActor;
import miranda.leitura.envio.dao.PainelDAO;
import miranda.leitura.envio.integracao.HistoricoDeEnvios;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.test.EmbeddedKafkaKraftBroker;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
class LeituraTest {
    private static final String TOKEN = "token-interno-de-teste-com-32-caracteres";
    private static final Instant T0 = Instant.parse("2026-01-05T12:00:00Z");
    private static final EmbeddedPostgres PG;
    private static final EmbeddedKafkaKraftBroker KAFKA = new EmbeddedKafkaKraftBroker(1, 6, EventoPublicado.TOPICO);
    private static final HttpServer ENVIOS;
    private static final HttpClient HTTP = HttpClient.newHttpClient();
    /** O que a aplicação envios falsa devolve na reconstrução. Nulo simula queda no meio. */
    private static volatile List<EventoPublicado> historico = List.of();
    private static volatile boolean cairNaSegundaPagina;

    static {
        try {
            PG = EmbeddedPostgres.start();
            ENVIOS = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        } catch (IOException e) {
            throw new ExceptionInInitializerError(e);
        }
        KAFKA.afterPropertiesSet();
        ENVIOS.createContext("/interno/historico", x -> {
            int apos = Integer.parseInt(x.getRequestURI().getQuery().replaceAll(".*apos=(\\d+).*", "$1"));
            boolean falhar = cairNaSegundaPagina && apos > 0 || !("Bearer " + TOKEN).equals(x.getRequestHeaders().getFirst("Authorization"));
            List<HistoricoDeEnvios.FatoGravado> pagina = IntStream.range(apos, Math.min(apos + 3, historico.size()))
                    .mapToObj(i -> new HistoricoDeEnvios.FatoGravado(i + 1, historico.get(i))).toList();
            byte[] corpo = JsonMapper.builder().build().writeValueAsBytes(pagina);
            x.getResponseHeaders().add("Content-Type", "application/json");
            x.sendResponseHeaders(falhar ? 500 : 200, corpo.length);
            x.getResponseBody().write(corpo);
            x.close();
        });
        ENVIOS.start();
    }

    @Autowired JdbcClient jdbc;
    @Autowired KafkaTemplate<String, String> kafka;
    @Autowired ProjetarFatoActor projecao;
    @Autowired PainelDAO painel;
    @Autowired LimparPainelActor limpeza;
    @Autowired ReconstruirPainelActor reconstrucao;
    @Value("${local.server.port}") int porta;

    @DynamicPropertySource
    static void propriedades(DynamicPropertyRegistry r) {
        r.add("spring.datasource.url", () -> PG.getJdbcUrl("postgres", "postgres"));
        r.add("spring.datasource.username", () -> "postgres");
        r.add("spring.kafka.bootstrap-servers", KAFKA::getBrokersAsString);
        r.add("MIRANDA_TOKEN_INTERNO", () -> TOKEN);
        r.add("miranda.envios-url", () -> "http://localhost:" + ENVIOS.getAddress().getPort());
    }

    @BeforeEach
    void limpar() {
        jdbc.sql("truncate painel_envio, linha_do_tempo, evento_ilegivel").update();
        cairNaSegundaPagina = false;
    }

    @Test
    void mensagemRepetidaEMensagemRuimNaoAtrapalham() {
        List<EventoPublicado> eventos = historia("ENV-1", "Goiania");
        eventos.forEach(this::publicar);
        kafka.send(EventoPublicado.TOPICO, "ENV-1", "sem cabeçalhos");
        eventos.forEach(this::publicar);
        historia("ENV-2", "Anapolis").forEach(this::publicar);
        kafka.flush();
        // Uma marca no fim de cada partição: quando todas chegam, nada deste teste sobra para o próximo.
        IntStream.range(0, 6).forEach(p -> kafka.send(EventoPublicado.TOPICO, p, "marca", "fim"));
        await().atMost(Duration.ofSeconds(30)).untilAsserted(() -> {
            assertThat(contar("linha_do_tempo")).isEqualTo(8);
            assertThat(contar("evento_ilegivel")).isEqualTo(1 + 6);
        });
        String detalhe = get("/api/envios/ENV-1").body();
        assertThat(detalhe).contains("\"status\":\"ENTREGUE\"", "\"transportadora\":\"veloz\"", "\"ultimoEventoEm\":\"2026-01-05T15:00:00Z\"");
        assertThat(get("/api/envios/NADA").statusCode()).isEqualTo(404);
    }

    @Test
    void qualquerOrdemDeChegadaDaOMesmoPainel() {
        List<EventoPublicado> eventos = new ArrayList<>(historia("ENV-1", "Goiania"));
        eventos.forEach(projecao::aplicar);
        String esperado = retrato();
        Random r = new Random(3);
        for (int i = 0; i < 50; i++) {
            limpar();
            Collections.shuffle(eventos, r);
            eventos.forEach(projecao::aplicar);
            eventos.forEach(projecao::aplicar);
            assertThat(retrato()).isEqualTo(esperado);
        }
    }

    /** Aceite da etapa 3, do lado da projeção. */
    @Test
    void projecaoApagadaVoltaIdentica() {
        historico = new ArrayList<>(historia("ENV-1", "Goiania"));
        historico.addAll(historia("ENV-2", "Anapolis"));
        historico.forEach(projecao::aplicar);
        String antes = retrato();
        jdbc.sql("truncate painel_envio, linha_do_tempo").update();
        jdbc.sql("insert into painel_envio values ('LIXO', 'x', 'x', 'CRIADO', 0, null, 1)").update();
        assertThat(post("/interno/reconstruir", TOKEN).body()).isEqualTo("{\"fatos\":8}");
        assertThat(retrato()).isEqualTo(antes);
        assertThat(post("/interno/reconstruir", "errado").statusCode()).isEqualTo(401);
    }

    @Test
    void quedaNoMeioDaReconstrucaoMantemOPainel() {
        historico = historia("ENV-1", "Goiania");
        historico.forEach(projecao::aplicar);
        String antes = retrato();
        cairNaSegundaPagina = true;
        assertThatThrownBy(reconstrucao::executar).isInstanceOf(org.springframework.web.client.RestClientException.class);
        assertThat(retrato()).isEqualTo(antes);
    }

    @Test
    void buscaPorNumeroCidadeStatusEPagina() {
        for (int i = 0; i < 60; i++) {
            projecao.aplicar(historia("ENV-%03d".formatted(i), i % 2 == 0 ? "Goiania" : "São Paulo").getFirst());
        }
        historia("OUTRO_1", "Goiania").forEach(projecao::aplicar);
        assertThat(ids("/api/envios?numero=env-01")).hasSize(10);
        assertThat(ids("/api/envios?cidade=s%C3%A3o%20p&apos=ENV-050")).containsExactly("ENV-051", "ENV-053", "ENV-055", "ENV-057", "ENV-059");
        assertThat(ids("/api/envios?status=ENTREGUE")).containsExactly("OUTRO_1");
        assertThat(ids("/api/envios?numero=%25")).as("curinga é texto comum").isEmpty();
        String primeira = get("/api/envios").body();
        assertThat(primeira).contains("\"proxima\":\"ENV-049\"");
        assertThat(ids("/api/envios?apos=ENV-049")).hasSize(11);
        assertThat(get("/api/envios?status=INEXISTENTE").statusCode()).isEqualTo(400);
        assertThat(get("/api/envios?numero=" + "x".repeat(41)).statusCode()).isEqualTo(400);
    }

    @Test
    void limpezaSoApagaEnvioSemNovidadeEQuandoConfigurada() {
        historia("VELHO", "Goiania").forEach(projecao::aplicar);
        historia("NOVO", "Goiania").forEach(projecao::aplicar);
        jdbc.sql("update linha_do_tempo set projetado_em = now() - interval '31 days' where envio_id = 'VELHO' or versao = 1").update();
        limpeza.executar();
        assertThat(contar("painel_envio")).isEqualTo(2);
        new LimparPainelActor(painel, Duration.ofDays(30)).executar();
        assertThat(ids("/api/envios")).containsExactly("NOVO");
        assertThat(contar("linha_do_tempo")).isEqualTo(4);
    }

    @Test
    void tokenCurtoNaoSobe() {
        assertThatThrownBy(() -> new Configuracao("curto", "")).isInstanceOf(IllegalArgumentException.class);
        assertThat(new Configuracao(TOKEN, "").toString()).doesNotContain(TOKEN);
    }

    private static List<EventoPublicado> historia(String id, String cidade) {
        List<EventoEnvio> fatos = List.of(new Registrado(id, T0.plusSeconds(99_999), "veloz", cidade), new Coletado(id, T0),
                new SaiuParaEntrega(id, T0.plusSeconds(7200)), new Entregue(id, T0.plusSeconds(10_800)));
        List<EventoPublicado> eventos = new ArrayList<>();
        Envio envio = Envio.novo(id);
        for (EventoEnvio fato : fatos) {
            Envio.Resultado r = envio.aplicar(fato);
            envio = r.envio();
            eventos.add(new EventoPublicado(UUID.randomUUID(), fato instanceof Registrado ? "/miranda/cadastro" : "/transportadoras/veloz",
                    Eventos.tipo(fato), id, fato.ocorridoEm(), envio.versao(), r.tardio(), envio.status(), envio.tentativas(), null,
                    Eventos.dados(fato)));
        }
        return eventos;
    }

    private void publicar(EventoPublicado e) {
        ProducerRecord<String, String> m = new ProducerRecord<>(EventoPublicado.TOPICO, e.envioId(), e.dados());
        for (Map.Entry<String, String> c : e.cabecalhos().entrySet()) {
            m.headers().add(c.getKey(), c.getValue().getBytes(StandardCharsets.UTF_8));
        }
        kafka.send(m);
    }

    private String retrato() {
        return jdbc.sql("""
                select (select string_agg(p::text, E'\\n' order by envio_id) from painel_envio p)
                    || (select string_agg((to_jsonb(l) - 'projetado_em')::text, E'\\n' order by envio_id, versao) from linha_do_tempo l)""").query(String.class).single();
    }

    private long contar(String tabela) { return jdbc.sql("select count(*) from " + tabela).query(Long.class).single(); }

    private List<String> ids(String caminho) {
        List<String> ids = new ArrayList<>();
        JsonMapper.builder().build().readTree(get(caminho).body()).get("envios").forEach(n -> ids.add(n.get("envioId").asString()));
        return ids;
    }

    private HttpResponse<String> get(String caminho) { return enviar(HttpRequest.newBuilder(uri(caminho)).GET()); }

    private HttpResponse<String> post(String caminho, String token) {
        return enviar(HttpRequest.newBuilder(uri(caminho)).header("Authorization", "Bearer " + token).POST(HttpRequest.BodyPublishers.noBody()));
    }

    private URI uri(String caminho) { return URI.create("http://localhost:" + porta + caminho); }

    private static HttpResponse<String> enviar(HttpRequest.Builder pedido) {
        try {
            return HTTP.send(pedido.build(), HttpResponse.BodyHandlers.ofString());
        } catch (IOException | InterruptedException e) {
            throw new IllegalStateException(e);
        }
    }

    @Test
    void recusaMantemOStatusQuandoQuemChamaNaoAceitaJson() {
        HttpResponse<String> r = enviar(HttpRequest.newBuilder(uri("/api/envios/NADA")).header("Accept", "text/html").GET());
        assertThat(r.statusCode()).isEqualTo(404);
        assertThat(r.headers().firstValue("Content-Type")).hasValue("application/json");
    }
}
