package miranda.leitura.envio.actor;

import miranda.leitura.comum.MotivoDaRecusa;
import miranda.leitura.comum.Recusa;
import miranda.leitura.envio.builder.PainelBuilder;
import miranda.leitura.envio.dao.PainelDAO;
import miranda.leitura.envio.dominio.EnvioNoPainel;
import miranda.leitura.envio.dto.DetalheDTO;
import org.springframework.stereotype.Component;

@Component
public class DetalharEnvioActor {

    private final PainelDAO painel;
    private final PainelBuilder builder;

    DetalharEnvioActor(PainelDAO painel, PainelBuilder builder) {
        this.painel = painel;
        this.builder = builder;
    }

    public DetalheDTO executar(String envioId) {
        EnvioNoPainel envio = painel.ler(envioId).orElseThrow(() -> new Recusa(MotivoDaRecusa.NAO_ENCONTRADO, "envio não encontrado"));
        return builder.detalhe(envio, painel.linhaDoTempo(envioId));
    }
}
