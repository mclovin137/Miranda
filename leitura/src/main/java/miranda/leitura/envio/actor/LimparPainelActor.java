package miranda.leitura.envio.actor;

import java.time.Duration;
import miranda.leitura.envio.dao.PainelDAO;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Acompanha a limpeza de demonstração de envios. Desligada quando não há retenção configurada. */
@Component
public class LimparPainelActor {

    private final PainelDAO painel;
    private final Duration retencao;

    public LimparPainelActor(PainelDAO painel, @Value("${miranda.retencao-envios}") Duration retencao) {
        this.painel = painel;
        this.retencao = retencao;
    }

    @Transactional
    public void executar() {
        if (retencao != null) {
            painel.apagarSemNovidade(retencao);
        }
    }
}
