package miranda.simulador;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import miranda.contratos.Assinatura;

/**
 * Mantém a demonstração viva em ritmo baixo: cada dia tem um lote com semente própria, e cada webhook sai quando o
 * instante do fato chega. Não guarda estado. Ao reiniciar, reenvia os últimos dias e a Miranda descarta o repetido.
 */
public final class Alimentador {
    /** Dias que uma história pode durar; lotes mais antigos já terminaram. */
    private static final int JANELA = 7;

    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    private final URI base;
    /** Segredo de cada transportadora. */
    private final Map<String, String> segredos;
    private final String token;
    private final int enviosPorDia;
    private final Clock relogio;
    private final Set<String> feitos = new HashSet<>();

    Alimentador(URI base, Map<String, String> segredos, String token, int enviosPorDia, Clock relogio) {
        this.base = base;
        this.segredos = Map.copyOf(segredos);
        this.token = token;
        this.enviosPorDia = enviosPorDia;
        this.relogio = relogio;
    }

    /** @return quantos webhooks saíram; uma falha interrompe a rodada e a próxima recomeça dali */
    int rodada() throws IOException, InterruptedException {
        Instant agora = relogio.instant();
        LocalDate hoje = agora.atOffset(ZoneOffset.UTC).toLocalDate();
        int enviados = 0;
        for (int i = JANELA; i >= 0; i--) {
            LocalDate dia = hoje.minusDays(i);
            int ordem = 0;
            for (Simulador.Chamada c : vencidas(dia, agora)) {
                String chave = dia + "/" + ordem++;
                if (feitos.contains(chave)) {
                    continue;
                }
                if (feitos.add("cadastro/" + c.envioId())) {
                    exigir(enviar("/envios", c.cadastro(), Map.of("Authorization", "Bearer " + token)), c.envioId());
                }
                byte[] segredo = segredos.get(c.transportadora()).getBytes(StandardCharsets.UTF_8);
                long instante = relogio.instant().getEpochSecond();
                exigir(enviar("/webhooks/" + c.transportadora(), c.corpo(), Map.of("X-Miranda-Instante", Long.toString(instante),
                        "X-Miranda-Assinatura", Assinatura.assinar(segredo, instante, c.corpo().getBytes(StandardCharsets.UTF_8)))), c.envioId());
                feitos.add(chave);
                enviados++;
            }
        }
        feitos.removeIf(f -> !f.startsWith("cadastro/") && LocalDate.parse(f.substring(0, 10)).isBefore(hoje.minusDays(JANELA)));
        return enviados;
    }

    /** Sai na ordem do lote; um fato fora de ordem espera os anteriores do mesmo envio, então chega atrasado de verdade. */
    List<Simulador.Chamada> vencidas(LocalDate dia, Instant agora) {
        Simulador.Config config = new Simulador.Config(dia.toEpochDay(), enviosPorDia, 0.10, 0.10, 0.10,
                dia.atStartOfDay().toInstant(ZoneOffset.UTC), "D" + dia.toString().replace("-", ""));
        Map<String, Instant> liberado = new HashMap<>();
        List<Simulador.Chamada> prontas = new ArrayList<>();
        for (Simulador.Chamada c : new Simulador(config).gerar()) {
            Instant quando = liberado.merge(c.envioId(), c.ocorridoEm(), (a, b) -> a.isAfter(b) ? a : b);
            if (!quando.isAfter(agora)) {
                prontas.add(c);
            }
        }
        return prontas;
    }

    private int enviar(String caminho, String corpo, Map<String, String> cabecalhos) throws IOException, InterruptedException {
        HttpRequest.Builder pedido = HttpRequest.newBuilder(base.resolve(caminho)).timeout(Duration.ofSeconds(10))
                .header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString(corpo));
        cabecalhos.forEach(pedido::header);
        return http.send(pedido.build(), HttpResponse.BodyHandlers.discarding()).statusCode();
    }

    private void exigir(int status, String envioId) throws IOException {
        if (status / 100 != 2) {
            feitos.remove("cadastro/" + envioId);
            throw new IOException("a Miranda respondeu " + status);
        }
    }

    public static void main(String[] args) throws InterruptedException {
        Alimentador a = new Alimentador(URI.create(System.getenv().getOrDefault("MIRANDA_ENVIOS_URL", "http://localhost:8081")),
                Map.of("veloz", System.getenv("MIRANDA_SEGREDO_VELOZ"), "rotasul", System.getenv("MIRANDA_SEGREDO_ROTASUL")),
                System.getenv("MIRANDA_TOKEN_INTERNO"),
                Integer.parseInt(System.getenv().getOrDefault("MIRANDA_ENVIOS_POR_DIA", "30")), Clock.systemUTC());
        while (true) {
            try {
                int n = a.rodada();
                if (n > 0) {
                    System.out.println(Instant.now() + " " + n + " webhooks enviados");
                }
            } catch (IOException e) {
                System.out.println(Instant.now() + " tentará de novo em um minuto: " + e);
            }
            Thread.sleep(Duration.ofMinutes(1));
        }
    }
}
