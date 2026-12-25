package miranda.envios.reentrega.service;

import java.time.Duration;
import java.util.Optional;
import miranda.contratos.Envio;
import miranda.contratos.EventoEnvio;
import miranda.contratos.EventoEnvio.DevolucaoSolicitada;
import miranda.contratos.EventoEnvio.Ocorrencia;
import miranda.contratos.EventoEnvio.SaiuParaEntrega;
import miranda.envios.reentrega.dominio.Etapa;
import miranda.envios.reentrega.dominio.Mudanca;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Service;

/** Regra dos prazos depois de uma ocorrência, sem banco e sem relógio. */
@Service
public class ReentregaService {

    @ConfigurationProperties("miranda.reentrega")
    public record Prazos(Duration novaTentativa, Duration devolucao) {}

    private final Prazos prazos;

    ReentregaService(Prazos prazos) {
        this.prazos = prazos;
    }

    public Optional<Mudanca> decidir(EventoEnvio evento, Envio envio, boolean tardio) {
        if (envio.status().finalizado()) {
            return Optional.of(new Mudanca(Etapa.CONCLUIDA, null, false));
        }
        if (evento instanceof DevolucaoSolicitada) {
            return Optional.of(new Mudanca(Etapa.AGUARDANDO_DEVOLUCAO, prazos.devolucao(), true));
        }
        if (tardio || envio.devolucaoSolicitada()) {
            return Optional.empty();
        }
        if (evento instanceof Ocorrencia o && o.motivo().contaTentativa()) {
            return Optional.of(new Mudanca(Etapa.AGUARDANDO_TENTATIVA, prazos.novaTentativa(), true));
        }
        return evento instanceof SaiuParaEntrega ? Optional.of(new Mudanca(Etapa.TENTATIVA_EM_CURSO, null, false)) : Optional.empty();
    }
}
