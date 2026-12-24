package miranda.envios;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Map;
import org.junit.jupiter.api.Test;

class EnvioControllerTest extends BaseDeTeste {
    private static final String COM_PESSOA = """
            {"id":"E1","transportadora":"veloz","cidadeDestino":"Goiania",
             "destinatario":{"nome":"Pessoa Ficticia","contato":"p@example.com","cpf":"000.000.000-00"}}""";

    @Test
    void cadastroEhIdempotenteERecusaIdDeOutroCadastro() {
        assertThat(interno("POST", "/envios", COM_PESSOA).statusCode()).isEqualTo(201);
        assertThat(interno("POST", "/envios", COM_PESSOA).statusCode()).isEqualTo(200);
        assertThat(interno("POST", "/envios", COM_PESSOA.replace("veloz", "rotasul")).statusCode()).isEqualTo(409);
        assertThat(contar("envio_evento")).isEqualTo(1);
        assertThat(contar("destinatario")).isEqualTo(1);
    }

    @Test
    void excluirAPessoaPreservaOHistoricoSemDadosPessoais() {
        interno("POST", "/envios", COM_PESSOA);
        assertThat(interno("POST", "/envios/por-cpf", "{\"cpf\":\"00000000000\"}").body()).isEqualTo("[\"E1\"]");
        String historico = interno("GET", "/envios/E1/historico", null).body();
        assertThat(historico).contains("miranda.envio.Registrado").doesNotContain("Pessoa", "example.com", "00000000000");

        assertThat(interno("DELETE", "/envios/E1/destinatario", null).statusCode()).isEqualTo(204);
        assertThat(interno("DELETE", "/envios/E1/destinatario", null).statusCode()).isEqualTo(404);
        assertThat(interno("POST", "/envios/por-cpf", "{\"cpf\":\"00000000000\"}").body()).isEqualTo("[]");
        assertThat(interno("GET", "/envios/E1/historico", null).body()).isEqualTo(historico);
    }

    @Test
    void recusaCadastroInvalido() {
        assertThat(interno("POST", "/envios", COM_PESSOA.replace("E1", " ")).statusCode()).isEqualTo(400);
        assertThat(interno("POST", "/envios", COM_PESSOA.replace("veloz", "outra")).statusCode()).isEqualTo(400);
        assertThat(interno("POST", "/envios", COM_PESSOA.replace("000.000", "abc")).statusCode()).isEqualTo(400);
        assertThat(contar("envio")).as("falha no destinatário desfaz o envio").isZero();
        assertThat(interno("GET", "/envios/NADA/historico", null).statusCode()).isEqualTo(404);
    }

    @Test
    void naoSobeComSegredoCurto() {
        Configuracao.Webhook webhook = new Configuracao.Webhook(Map.of("veloz", "curto"), 10);
        assertThatThrownBy(() -> new Configuracao(webhook, TOKEN, TOKEN)).hasMessageContaining("veloz").hasMessageNotContaining("curto");
        assertThat(new Configuracao(new Configuracao.Webhook(Map.of(), 10), TOKEN, TOKEN).toString()).doesNotContain(TOKEN);
    }
}
