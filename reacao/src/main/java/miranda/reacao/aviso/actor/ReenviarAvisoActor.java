package miranda.reacao.aviso.actor;

import miranda.reacao.aviso.dao.AvisoDAO;
import miranda.reacao.comum.MotivoDaRecusa;
import miranda.reacao.comum.Recusa;
import org.springframework.stereotype.Component;

/** Alguém conferiu que o aviso não saiu e decidiu mandar de novo. */
@Component
public class ReenviarAvisoActor {

    private final AvisoDAO avisos;

    ReenviarAvisoActor(AvisoDAO avisos) {
        this.avisos = avisos;
    }

    public void executar(long id) {
        if (!avisos.liberarDaRevisao(id)) {
            throw new Recusa(MotivoDaRecusa.CONFLITO, "o aviso não está em revisão");
        }
    }
}
