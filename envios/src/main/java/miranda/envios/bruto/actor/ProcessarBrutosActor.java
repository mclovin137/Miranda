package miranda.envios.bruto.actor;

import java.util.Optional;
import miranda.envios.bruto.dao.EventoBrutoDAO;
import miranda.envios.bruto.dominio.EventoBruto;
import miranda.envios.bruto.dominio.MotivoDaRevisao;
import miranda.envios.bruto.dominio.SituacaoDoBruto;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.NonTransientDataAccessException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Aplica os eventos brutos na ordem de chegada, um por transação. A trava consultiva deixa um só processador
 * ativo mesmo com duas instâncias; se ele cair, a transação desfaz e outro recomeça do mesmo evento.
 */
@Component
public class ProcessarBrutosActor {

    private static final Logger LOG = LoggerFactory.getLogger(ProcessarBrutosActor.class);

    private final EventoBrutoDAO brutos;
    private final AplicarBrutoActor aplicar;
    private final TransactionTemplate transacao;

    ProcessarBrutosActor(EventoBrutoDAO brutos, AplicarBrutoActor aplicar, TransactionTemplate transacao) {
        this.brutos = brutos;
        this.aplicar = aplicar;
        this.transacao = transacao;
    }

    /** @return quantos eventos brutos foram processados até a fila esvaziar ou outra instância assumir */
    public int executar() {
        int processados = 0;
        while (processarUm()) {
            processados++;
        }
        return processados;
    }

    private boolean processarUm() {
        EventoBruto[] atual = new EventoBruto[1];
        try {
            return Boolean.TRUE.equals(transacao.execute(t -> {
                Optional<EventoBruto> bruto = brutos.travarProximo();
                bruto.ifPresent(b -> {
                    atual[0] = b;
                    aplicar.executar(b);
                });
                return bruto.isPresent();
            }));
        } catch (NonTransientDataAccessException | IllegalArgumentException | IllegalStateException e) {
            if (atual[0] == null) {
                throw e;
            }
            // Erro que se repetiria para sempre: tira o evento da frente da fila e guarda para análise.
            LOG.error("evento bruto {} foi para revisão", atual[0].id(), e);
            transacao.executeWithoutResult(t -> {
                brutos.mandarParaRevisao(atual[0].id(), 0, MotivoDaRevisao.ERRO_INTERNO, e.getClass().getSimpleName());
                brutos.concluir(atual[0].id(), SituacaoDoBruto.REVISAO);
            });
            return true;
        }
    }
}
