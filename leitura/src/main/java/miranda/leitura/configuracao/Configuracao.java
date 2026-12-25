package miranda.leitura.configuracao;

import java.nio.charset.StandardCharsets;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("miranda")
public record Configuracao(String tokenInterno, String enviosUrl) {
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
