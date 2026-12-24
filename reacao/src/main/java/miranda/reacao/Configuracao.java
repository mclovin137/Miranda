package miranda.reacao;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("miranda")
public record Configuracao(String tokenInterno, Avisos avisos) {
    public record Avisos(int tentativas, Duration espera, Duration abandono) {}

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
