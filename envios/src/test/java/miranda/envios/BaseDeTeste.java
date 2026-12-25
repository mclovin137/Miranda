package miranda.envios;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import miranda.contratos.Assinatura;
import miranda.envios.bruto.actor.ProcessarBrutosActor;
import miranda.simulador.Simulador;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.kafka.test.EmbeddedKafkaKraftBroker;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/** Sobe a aplicação inteira com HTTP e PostgreSQL reais. Os agendamentos ficam desligados: o teste decide quando rodar. */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT, properties = "miranda.agendamentos=false")
abstract class BaseDeTeste {
    static final String SEGREDO = "segredo-de-teste-com-32-caracteres!!";
    static final String TOKEN = "token-interno-de-teste-com-32-caracteres";
    private static final EmbeddedPostgres PG = iniciar();
    static final EmbeddedKafkaKraftBroker KAFKA = kafka();
    private static final HttpClient HTTP = HttpClient.newHttpClient();

    @Autowired JdbcClient jdbc;
    @Autowired ProcessarBrutosActor processador;
    @Value("${local.server.port}") int porta;

    private static EmbeddedPostgres iniciar() {
        try {
            return EmbeddedPostgres.start();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private static EmbeddedKafkaKraftBroker kafka() {
        EmbeddedKafkaKraftBroker kafka = new EmbeddedKafkaKraftBroker(1, 1);
        kafka.afterPropertiesSet();
        return kafka;
    }

    @DynamicPropertySource
    static void propriedades(DynamicPropertyRegistry r) {
        r.add("spring.datasource.url", () -> PG.getJdbcUrl("postgres", "postgres"));
        r.add("spring.datasource.username", () -> "postgres");
        r.add("spring.kafka.bootstrap-servers", KAFKA::getBrokersAsString);
        r.add("MIRANDA_SEGREDO_VELOZ", () -> SEGREDO);
        r.add("MIRANDA_SEGREDO_ROTASUL", () -> SEGREDO);
        r.add("MIRANDA_TOKEN_INTERNO", () -> TOKEN);
        r.add("MIRANDA_CHAVE_CPF", () -> "chave-de-cpf-de-teste-com-32-caracteres");
    }

    @BeforeEach
    void limpar() {
        jdbc.sql("truncate evento_bruto, envio, destinatario, outbox restart identity cascade").update();
    }

    HttpResponse<String> webhook(String transportadora, String corpo) {
        return webhook(transportadora, corpo, Instant.now().getEpochSecond(), SEGREDO);
    }

    HttpResponse<String> webhook(String transportadora, String corpo, long instante, String segredo) {
        byte[] bytes = corpo.getBytes(StandardCharsets.UTF_8);
        return enviar(pedido("/webhooks/" + transportadora)
                .header("X-Miranda-Instante", Long.toString(instante))
                .header("X-Miranda-Assinatura", Assinatura.assinar(segredo.getBytes(StandardCharsets.UTF_8), instante, bytes))
                .POST(HttpRequest.BodyPublishers.ofByteArray(bytes)));
    }

    HttpRequest.Builder pedido(String caminho) {
        return HttpRequest.newBuilder(URI.create("http://localhost:" + porta + caminho)).header("Content-Type", "application/json");
    }

    HttpResponse<String> interno(String metodo, String caminho, String corpo) {
        return enviar(pedido(caminho).header("Authorization", "Bearer " + TOKEN)
                .method(metodo, corpo == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(corpo)));
    }

    static HttpResponse<String> enviar(HttpRequest.Builder pedido) {
        try {
            return HTTP.send(pedido.build(), HttpResponse.BodyHandlers.ofString());
        } catch (IOException e) {
            throw new IllegalStateException(e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }

    void cadastrar(String id, String transportadora) {
        int status = interno("POST", "/envios",
                "{\"id\":\"%s\",\"transportadora\":\"%s\",\"cidadeDestino\":\"Goiania\"}".formatted(id, transportadora)).statusCode();
        if (status != 201) {
            throw new IllegalStateException("cadastro devolveu " + status);
        }
    }

    /** Cadastra todos os envios citados pelo lote. */
    void cadastrar(List<Simulador.Chamada> lote) {
        lote.stream().collect(java.util.stream.Collectors.toMap(Simulador.Chamada::envioId, Simulador.Chamada::transportadora, (a, b) -> a))
                .forEach(this::cadastrar);
    }

    long contar(String tabela) {
        return jdbc.sql("select count(*) from " + tabela).query(Long.class).single();
    }
}
