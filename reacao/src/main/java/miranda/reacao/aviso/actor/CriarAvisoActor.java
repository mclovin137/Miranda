package miranda.reacao.aviso.actor;

import miranda.contratos.EventoPublicado;
import miranda.reacao.aviso.dao.AvisoDAO;
import miranda.reacao.aviso.integracao.CanalSimulado;
import miranda.reacao.aviso.service.AvisoService;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Transforma um fato em aviso pendente. O id do evento e o aviso entram juntos, então repetição não gera aviso novo. */
@Component
public class CriarAvisoActor {

    private final AvisoDAO avisos;
    private final AvisoService service;

    CriarAvisoActor(AvisoDAO avisos, AvisoService service) {
        this.avisos = avisos;
        this.service = service;
    }

    @Transactional
    public void executar(EventoPublicado evento) {
        if (avisos.marcarVisto(evento.id()) && service.merece(evento)) {
            avisos.criar(evento.id(), CanalSimulado.NOME, evento.envioId(), evento.tipo());
        }
    }
}
