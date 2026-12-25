package miranda.envios;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.http.HttpResponse;
import java.util.Map;
import miranda.envios.configuracao.Configuracao;
import miranda.envios.envio.dto.BuscaPorCpfDTO;
import miranda.envios.envio.dto.NovoEnvioDTO;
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
        assertThat(interno("POST", "/envios", COM_PESSOA.replace("\"id\"", "\"versao\":9,\"id\"")).statusCode()).as("campo não declarado").isEqualTo(400);
        assertThat(interno("POST", "/envios", COM_PESSOA.replace("E1", " ")).body())
                .isEqualTo("{\"codigo\":\"ENTRADA_INVALIDA\",\"mensagem\":\"campo inválido: id\"}");
        assertThat(contar("envio")).as("falha no destinatário desfaz o envio").isZero();
        assertThat(interno("GET", "/envios/NADA/historico", null).statusCode()).isEqualTo(404);
    }

    @Test
    void naoSobeComSegredoCurto() {
        Configuracao.Webhook webhook = new Configuracao.Webhook(Map.of("veloz", "curto"), 10);
        assertThatThrownBy(() -> new Configuracao(webhook, TOKEN, TOKEN)).hasMessageContaining("veloz").hasMessageNotContaining("curto");
        assertThat(new Configuracao(new Configuracao.Webhook(Map.of(), 10), TOKEN, TOKEN).toString()).doesNotContain(TOKEN);
    }

    @Test
    void dadoPessoalNaoApareceEmTexto() {
        assertThat(new NovoEnvioDTO("E1", "veloz", "Goiania", new NovoEnvioDTO.DestinatarioDTO("Pessoa", "p@example.com", "00000000000")).toString())
                .contains("E1").doesNotContain("Pessoa", "example.com", "00000000000");
        assertThat(new BuscaPorCpfDTO("00000000000").toString()).doesNotContain("00000000000");
    }

    @Test
    void recusaMantemOStatusQuandoQuemChamaNaoAceitaJson() {
        HttpResponse<String> r = enviar(pedido("/envios/NADA/historico").header("Authorization", "Bearer " + TOKEN).header("Accept", "text/plain").GET());
        assertThat(r.statusCode()).isEqualTo(404);
        assertThat(r.headers().firstValue("Content-Type")).hasValue("application/json");
    }

    @Test
    void buscaPorCpfTrazTodosOsEnvios() {
        interno("POST", "/envios", COM_PESSOA);
        jdbc.sql("""
                insert into envio (id, transportadora, cidade_destino, destinatario_id)
                select 'X' || n, 'veloz', 'Goiania', (select destinatario_id from envio where id = 'E1') from generate_series(1, 1000) n""").update();
        assertThat(interno("POST", "/envios/por-cpf", "{\"cpf\":\"00000000000\"}").body().split(",")).hasSize(1001);
    }
}
