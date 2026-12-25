package miranda.reacao.aviso.integracao;

import miranda.reacao.aviso.dao.MensagemSimuladaDAO;
import miranda.reacao.aviso.dominio.Aviso;
import org.springframework.stereotype.Component;

/** Guarda a mensagem em vez de mandar e-mail. Um canal real buscaria o contato em envios só na hora de enviar. */
@Component
public class CanalSimulado implements ICanal {

    public static final String NOME = "simulado";

    private final MensagemSimuladaDAO mensagens;

    CanalSimulado(MensagemSimuladaDAO mensagens) {
        this.mensagens = mensagens;
    }

    @Override
    public void enviar(Aviso aviso, String texto) {
        mensagens.gravar(aviso.id(), aviso.envioId(), texto);
    }
}
