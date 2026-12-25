package miranda.leitura.envio.actor;

import java.util.List;
import miranda.contratos.Envio;
import miranda.leitura.envio.builder.PainelBuilder;
import miranda.leitura.envio.dao.PainelDAO;
import miranda.leitura.envio.dominio.Busca;
import miranda.leitura.envio.dominio.EnvioNoPainel;
import miranda.leitura.envio.dto.PaginaDTO;
import miranda.leitura.envio.service.PainelService;
import org.springframework.stereotype.Component;

@Component
public class BuscarEnviosActor {

    private final PainelDAO painel;
    private final PainelService service;
    private final PainelBuilder builder;

    BuscarEnviosActor(PainelDAO painel, PainelService service, PainelBuilder builder) {
        this.painel = painel;
        this.service = service;
        this.builder = builder;
    }

    public PaginaDTO executar(String numero, String cidade, Envio.Status status, String apos) {
        List<EnvioNoPainel> lidos = painel.buscar(service.conferir(new Busca(numero, cidade, status, apos)), service.linhasAPedir());
        return builder.pagina(service.cortar(lidos), service.haMais(lidos));
    }
}
