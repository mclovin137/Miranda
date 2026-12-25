package miranda.reacao.ilegivel.actor;

import java.util.Map;
import miranda.reacao.ilegivel.dao.MensagemIlegivelDAO;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/** Mensagem que não pôde virar aviso fica guardada para análise. */
@Component
public class GuardarIlegivelActor {

    private static final Logger LOG = LoggerFactory.getLogger(GuardarIlegivelActor.class);

    private final MensagemIlegivelDAO ilegiveis;

    GuardarIlegivelActor(MensagemIlegivelDAO ilegiveis) {
        this.ilegiveis = ilegiveis;
    }

    public void executar(String chave, Map<String, String> cabecalhos, String corpo) {
        LOG.error("evento {} não pôde virar aviso", chave);
        String doEvento = cabecalhos.entrySet().stream().filter(c -> c.getKey().startsWith("ce_")).toList().toString();
        ilegiveis.guardar(chave, semNulo(doEvento), corpo == null ? null : semNulo(corpo));
    }

    private static String semNulo(String texto) {
        return texto.replace('\0', '?');
    }
}
