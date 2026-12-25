package miranda.reacao.aviso.service;

import java.time.Duration;
import java.util.Set;
import miranda.contratos.EventoPublicado;
import miranda.reacao.aviso.dominio.Aviso;
import miranda.reacao.aviso.dominio.NaoEnviado;
import miranda.reacao.configuracao.Configuracao;
import org.springframework.stereotype.Service;

@Service
public class AvisoService {

    private static final Set<String> AVISA = Set.of("miranda.envio.SaiuParaEntrega", "miranda.envio.Ocorrencia",
            "miranda.envio.Entregue", "miranda.envio.DevolucaoSolicitada");

    private final int tentativas;
    private final Duration espera;

    AvisoService(Configuracao configuracao) {
        this.tentativas = configuracao.avisos().tentativas();
        this.espera = configuracao.avisos().espera();
    }

    /** "Saiu para entrega" que chega depois da entrega só confundiria quem recebe. */
    public boolean merece(EventoPublicado evento) {
        return !evento.tardio() && AVISA.contains(evento.tipo());
    }

    public boolean esgotou(Aviso aviso) {
        return aviso.tentativas() >= tentativas;
    }

    /** Dobra a cada tentativa. */
    public Duration espera(Aviso aviso) {
        return espera.multipliedBy(1L << (aviso.tentativas() - 1));
    }

    public String texto(Aviso aviso) {
        String modelo = switch (aviso.tipo()) {
            case "miranda.envio.SaiuParaEntrega" -> "Sua encomenda %s saiu para entrega.";
            case "miranda.envio.Ocorrencia" -> "Houve um problema com a encomenda %s. Estamos acompanhando.";
            case "miranda.envio.Entregue" -> "Sua encomenda %s foi entregue.";
            case "miranda.envio.DevolucaoSolicitada" -> "Remetente: pedimos a devolução da encomenda %s após três tentativas.";
            default -> throw new NaoEnviado("sem texto para " + aviso.tipo());
        };
        return modelo.formatted(aviso.envioId());
    }
}
