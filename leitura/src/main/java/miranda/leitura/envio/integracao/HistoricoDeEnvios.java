package miranda.leitura.envio.integracao;

import java.util.List;
import miranda.contratos.EventoPublicado;
import miranda.leitura.configuracao.Configuracao;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/** Lê o histórico da aplicação envios por HTTP. A leitura nunca abre o banco dela. */
@Component
public class HistoricoDeEnvios {

    public record FatoGravado(long posicao, EventoPublicado evento) {}

    private final RestClient envios;

    HistoricoDeEnvios(RestClient.Builder cliente, Configuracao configuracao) {
        this.envios = cliente.baseUrl(configuracao.enviosUrl()).defaultHeader("Authorization", "Bearer " + configuracao.tokenInterno()).build();
    }

    public List<FatoGravado> pagina(long apos) {
        List<FatoGravado> pagina = envios.get().uri("/interno/historico?apos={apos}&limite=1000", apos).retrieve()
                .body(new ParameterizedTypeReference<>() {});
        if (pagina == null) {
            throw new IllegalStateException("envios devolveu histórico vazio sem lista");
        }
        return pagina;
    }
}
