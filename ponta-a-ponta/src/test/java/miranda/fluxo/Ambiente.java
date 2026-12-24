package miranda.fluxo;

import static java.util.Map.entry;
import static org.awaitility.Awaitility.await;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import miranda.contratos.Assinatura;
import miranda.simulador.Simulador;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

/** Sistema completo em processos separados, com um banco por aplicação. */
final class Ambiente implements AutoCloseable {
    static final String SEGREDO = "segredo-de-teste-com-32-caracteres!!";
    static final String TOKEN = "token-interno-de-teste-com-32-caracteres";

    /** A demonstração usa as portas que o painel espera; os testes usam portas livres. */
    private static final boolean FIXAS = Boolean.getBoolean("miranda.portas-fixas");
    private static final Map<String, Integer> PADRAO = Map.of("envios", 8081, "leitura", 8082, "reacao", 8083);

    /** Chave de {@code extras}: as aplicações sobem com o broker parado, antes de existir qualquer tópico. */
    static final String SEM_KAFKA = "SEM_KAFKA";

    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    private final Path pasta;
    private final EmbeddedPostgres pg;
    private final Map<String, Integer> portas = new TreeMap<>();
    private final Map<String, JdbcClient> bancos = new TreeMap<>();
    private final Map<String, Processo> aplicacoes = new TreeMap<>();
    private final int portaKafka;
    final Processo kafka;

    /** @param extras variáveis de ambiente além das padrão, iguais para todas as aplicações */
    Ambiente(Map<String, String> extras, String... nomes) throws IOException, InterruptedException {
        pasta = Files.createDirectories(Path.of("target", "processos", Long.toString(System.nanoTime())).toAbsolutePath());
        pg = EmbeddedPostgres.builder().setServerConfig("wal_level", "logical").start();
        JdbcClient admin = banco("postgres");
        portaKafka = Processo.portaLivre();
        kafka = Processo.kafka(portaKafka, pasta);
        if (extras.containsKey(SEM_KAFKA)) {
            kafka.matar();
        }
        for (String nome : nomes) {
            portas.put(nome, FIXAS ? PADRAO.get(nome) : Processo.portaLivre());
        }
        for (String nome : nomes) {
            admin.sql("create database " + nome).update();
            bancos.put(nome, banco(nome));
            Map<String, String> ambiente = new TreeMap<>(extras);
            ambiente.putAll(Map.ofEntries(
                    entry("PORT", portas.get(nome).toString()),
                    entry("MIRANDA_DB_URL", pg.getJdbcUrl("postgres", nome)), entry("MIRANDA_DB_USUARIO", "postgres"),
                    entry("MIRANDA_KAFKA", "localhost:" + portaKafka),
                    entry("MIRANDA_ENVIOS_URL", "http://localhost:" + portas.get("envios")),
                    entry("MIRANDA_ESTADO_DIR", pasta.resolve("streams").toString()), entry("MIRANDA_PRAZO_VERIFICACAO", "1s"),
                    entry("MIRANDA_SEGREDO_VELOZ", SEGREDO), entry("MIRANDA_SEGREDO_ROTASUL", SEGREDO),
                    entry("MIRANDA_TOKEN_INTERNO", TOKEN), entry("MIRANDA_CHAVE_CPF", "chave-de-cpf-de-teste-com-32-caracteres")));
            aplicacoes.put(nome, Processo.aplicacao(nome, ambiente, pasta));
        }
        esperarSaudaveis();
    }

    private JdbcClient banco(String nome) {
        return JdbcClient.create(new DriverManagerDataSource(pg.getJdbcUrl("postgres", nome), "postgres", ""));
    }

    void esperarSaudaveis() {
        aplicacoes.keySet().forEach(nome -> await("saúde de " + nome + ", ver " + pasta).atMost(Duration.ofSeconds(90))
                .pollInterval(Duration.ofMillis(300)).ignoreExceptions()
                .until(() -> get(nome, "/actuator/health").statusCode() == 200));
    }

    /** Kafka Connect com o conector de conector/, trocando só os endereços. */
    Processo iniciarDebezium() throws IOException {
        return Processo.connect(portaKafka, pg.getPort(), pasta);
    }

    Processo app(String nome) { return aplicacoes.get(nome); }

    JdbcClient db(String nome) { return bancos.get(nome); }

    long contar(String app, String tabela) {
        return db(app).sql("select count(*) from " + tabela).query(Long.class).single();
    }

    HttpResponse<String> get(String app, String caminho) { return enviar(pedido(app, caminho).GET()); }

    HttpResponse<String> post(String app, String caminho, String corpo) {
        return enviar(pedido(app, caminho).header("Authorization", "Bearer " + TOKEN).POST(HttpRequest.BodyPublishers.ofString(corpo)));
    }

    void cadastrar(List<Simulador.Chamada> lote) {
        Map<String, Simulador.Chamada> envios = new TreeMap<>();
        lote.forEach(c -> envios.putIfAbsent(c.envioId(), c));
        envios.forEach((id, c) -> {
            int status = post("envios", "/envios", c.cadastro()).statusCode();
            if (status != 201) {
                throw new IllegalStateException("cadastro devolveu " + status);
            }
        });
    }

    int webhook(Simulador.Chamada c) { return webhook(c.transportadora(), c.corpo()); }

    int webhook(String transportadora, String corpo) {
        long agora = Instant.now().getEpochSecond();
        byte[] bytes = corpo.getBytes(StandardCharsets.UTF_8);
        return enviar(pedido("envios", "/webhooks/" + transportadora).header("X-Miranda-Instante", Long.toString(agora))
                .header("X-Miranda-Assinatura", Assinatura.assinar(SEGREDO.getBytes(StandardCharsets.UTF_8), agora, bytes))
                .POST(HttpRequest.BodyPublishers.ofByteArray(bytes))).statusCode();
    }

    private HttpRequest.Builder pedido(String app, String caminho) {
        return HttpRequest.newBuilder(URI.create("http://localhost:" + portas.get(app) + caminho))
                .timeout(Duration.ofSeconds(30)).header("Content-Type", "application/json");
    }

    private HttpResponse<String> enviar(HttpRequest.Builder pedido) {
        try {
            return http.send(pedido.build(), HttpResponse.BodyHandlers.ofString());
        } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }

    @Override
    public void close() throws IOException {
        aplicacoes.values().forEach(Processo::close);
        kafka.close();
        pg.close();
    }
}
