package miranda.envios.manutencao.actor;

import java.time.Duration;
import miranda.envios.bruto.dao.EventoBrutoDAO;
import miranda.envios.manutencao.dao.RetencaoDAO;
import miranda.envios.outbox.dao.OutboxDAO;
import miranda.envios.outbox.dominio.ModoDaOutbox;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Apaga o que já cumpriu o papel. O que está pendente ou em revisão nunca é apagado aqui. */
@Component
public class LimparActor {

    @ConfigurationProperties("miranda.retencao")
    public record Retencao(Duration transitorios, Duration envios) {}

    private final EventoBrutoDAO brutos;
    private final OutboxDAO outbox;
    private final RetencaoDAO envios;
    private final Retencao retencao;
    private final ModoDaOutbox modo;

    public LimparActor(EventoBrutoDAO brutos, OutboxDAO outbox, RetencaoDAO envios, Retencao retencao, @Value("${miranda.outbox.modo}") ModoDaOutbox modo) {
        this.brutos = brutos;
        this.outbox = outbox;
        this.envios = envios;
        this.retencao = retencao;
        this.modo = modo;
    }

    @Transactional
    public void executar() {
        brutos.apagarConcluidos(retencao.transitorios());
        if (modo == ModoDaOutbox.CONSULTA) {
            outbox.apagarPublicados(retencao.transitorios());
        } else {
            outbox.apagarCriados(retencao.transitorios());
        }
        if (retencao.envios() != null) {
            envios.apagarEnviosParados(retencao.envios());
        }
    }
}
