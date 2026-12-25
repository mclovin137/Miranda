package miranda.leitura.ilegivel.actor;

import miranda.leitura.comum.Cabecalhos;
import miranda.leitura.ilegivel.dao.MensagemIlegivelDAO;
import miranda.leitura.ilegivel.dominio.MensagemIlegivel;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/** Mensagem que nunca vai passar sai da frente das outras e fica guardada para análise. */
@Component
public class GuardarIlegivelActor {

    private static final Logger LOG = LoggerFactory.getLogger(GuardarIlegivelActor.class);
    private static final int TAMANHO_DO_ERRO = 500;

    private final MensagemIlegivelDAO ilegiveis;

    GuardarIlegivelActor(MensagemIlegivelDAO ilegiveis) {
        this.ilegiveis = ilegiveis;
    }

    public void executar(ConsumerRecord<?, ?> m, Exception erro) {
        Throwable causa = erro.getCause() == null ? erro : erro.getCause();
        LOG.error("mensagem ilegível em {}-{}@{}", m.topic(), m.partition(), m.offset(), causa);
        String motivo = String.valueOf(causa);
        ilegiveis.guardar(new MensagemIlegivel(m.topic(), m.partition(), m.offset(), texto(m.key()), texto(Cabecalhos.ler(m)), texto(m.value()),
                motivo.substring(0, Math.min(TAMANHO_DO_ERRO, motivo.length()))));
    }

    private static String texto(Object valor) {
        return valor == null ? null : valor.toString().replace('\0', '?');
    }
}
