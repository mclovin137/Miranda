package miranda.reacao.configuracao;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import miranda.contratos.Envio.Status;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("miranda")
public record Configuracao(String tokenInterno, Avisos avisos, Prazo prazo) {
    public record Avisos(int tentativas, Duration espera, Duration abandono) {}

    public record Prazo(Duration verificacao, Duration guardarFinalizados, Map<Status, Duration> limites) {}

    public Configuracao {
        if (tokenInterno == null || tokenInterno.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalArgumentException("token interno precisa de ao menos 32 caracteres");
        }
    }

    @Override
    public String toString() {
        return "Configuracao[segredos omitidos]";
    }
}
