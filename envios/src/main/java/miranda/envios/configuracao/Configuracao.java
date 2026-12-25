package miranda.envios.configuracao;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** Falha na partida se algum segredo estiver ausente ou curto: aplicação sem segredo não deve atender. */
@ConfigurationProperties("miranda")
public record Configuracao(Webhook webhook, String tokenInterno, String chaveCpf) {
    private static final int TAMANHO_MINIMO = 32;

    public record Webhook(Map<String, String> segredos, int corpoMaximo) {}

    public Configuracao {
        webhook.segredos().forEach((nome, valor) -> exigir("segredo de " + nome, valor));
        exigir("token interno", tokenInterno);
        exigir("chave do CPF", chaveCpf);
    }

    private static void exigir(String nome, String valor) {
        if (valor == null || valor.getBytes(StandardCharsets.UTF_8).length < TAMANHO_MINIMO) {
            throw new IllegalArgumentException(nome + " precisa de ao menos " + TAMANHO_MINIMO + " caracteres");
        }
    }

    @Override
    public String toString() {
        return "Configuracao[segredos omitidos]";
    }
}
