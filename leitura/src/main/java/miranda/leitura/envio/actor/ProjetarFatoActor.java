package miranda.leitura.envio.actor;

import miranda.contratos.EventoPublicado;
import miranda.leitura.envio.dao.PainelDAO;
import miranda.leitura.envio.service.PainelService;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class ProjetarFatoActor {

    private final PainelDAO painel;
    private final PainelService service;

    ProjetarFatoActor(PainelDAO painel, PainelService service) {
        this.painel = painel;
        this.service = service;
    }

    /** Fato vindo do Kafka: espera se houver reconstrução em curso. */
    @Transactional
    public void receber(EventoPublicado evento) {
        painel.esperarReconstrucao();
        aplicar(evento);
    }

    @Transactional
    public void aplicar(EventoPublicado evento) {
        if (painel.incluirNaLinha(evento)) {
            painel.atualizar(service.projetar(evento));
        }
    }
}
