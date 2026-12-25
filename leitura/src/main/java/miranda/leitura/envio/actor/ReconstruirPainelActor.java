package miranda.leitura.envio.actor;

import java.util.List;
import miranda.leitura.envio.dao.PainelDAO;
import miranda.leitura.envio.dto.ReconstrucaoDTO;
import miranda.leitura.envio.integracao.HistoricoDeEnvios;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Refaz a projeção a partir do histórico, sem Kafka e portanto sem avisos. Tudo acontece numa transação: o painel
 * continua mostrando a versão antiga até o fim, e uma falha no meio não muda nada. Os consumidores esperam; o que
 * chegar enquanto isso é aplicado depois, e a repetição é descartada pela versão.
 *
 * <p>É a exceção à regra de não chamar outra aplicação com transação aberta: é uma operação manual e rara, e a
 * alternativa seria guardar o histórico inteiro na memória.
 */
@Component
public class ReconstruirPainelActor {

    private final PainelDAO painel;
    private final HistoricoDeEnvios historico;
    private final ProjetarFatoActor projetar;

    ReconstruirPainelActor(PainelDAO painel, HistoricoDeEnvios historico, ProjetarFatoActor projetar) {
        this.painel = painel;
        this.historico = historico;
        this.projetar = projetar;
    }

    @Transactional
    public ReconstrucaoDTO executar() {
        painel.travarParaReconstruir();
        painel.esvaziar();
        long posicao = 0;
        long total = 0;
        List<HistoricoDeEnvios.FatoGravado> pagina;
        while (!(pagina = historico.pagina(posicao)).isEmpty()) {
            pagina.forEach(f -> projetar.aplicar(f.evento()));
            posicao = pagina.getLast().posicao();
            total += pagina.size();
        }
        return new ReconstrucaoDTO(total);
    }
}
