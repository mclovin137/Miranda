package miranda.envios.envio.actor;

import miranda.envios.comum.MotivoDaRecusa;
import miranda.envios.comum.Recusa;
import miranda.envios.envio.dao.DestinatarioDAO;
import org.springframework.stereotype.Component;

/** Exclusão pedida pelo titular: apaga a pessoa e preserva os fatos do envio. */
@Component
public class ExcluirDestinatarioActor {

    private final DestinatarioDAO destinatarios;

    ExcluirDestinatarioActor(DestinatarioDAO destinatarios) {
        this.destinatarios = destinatarios;
    }

    public void executar(String envioId) {
        if (!destinatarios.excluir(envioId)) {
            throw new Recusa(MotivoDaRecusa.NAO_ENCONTRADO, "destinatário não encontrado");
        }
    }
}
