package miranda.envios.bruto.actor;

import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import miranda.envios.bruto.dao.EventoBrutoDAO;
import miranda.envios.bruto.dominio.EventoBruto;
import miranda.envios.bruto.dominio.Item;
import miranda.envios.bruto.dominio.MotivoDaRevisao;
import miranda.envios.bruto.dominio.SituacaoDoBruto;
import miranda.envios.bruto.integracao.ITradutor;
import miranda.envios.bruto.service.RelogioDaOrigemService;
import miranda.envios.historico.actor.RegistrarFatoActor;
import miranda.envios.historico.dominio.Origem;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Traduz um evento bruto e registra cada fato dele. O que não puder ser aplicado vai para revisão sem perder o resto. */
@Component
public class AplicarBrutoActor {

    private final Map<String, ITradutor> tradutores;
    private final RelogioDaOrigemService relogioDaOrigem;
    private final RegistrarFatoActor registrar;
    private final EventoBrutoDAO brutos;

    AplicarBrutoActor(List<ITradutor> tradutores, RelogioDaOrigemService relogioDaOrigem, RegistrarFatoActor registrar, EventoBrutoDAO brutos) {
        this.tradutores = tradutores.stream().collect(Collectors.toMap(ITradutor::transportadora, Function.identity()));
        this.relogioDaOrigem = relogioDaOrigem;
        this.registrar = registrar;
        this.brutos = brutos;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void executar(EventoBruto bruto) {
        ITradutor tradutor = tradutores.get(bruto.transportadora());
        if (tradutor == null) {
            throw new IllegalStateException("sem tradutor para " + bruto.transportadora());
        }
        List<Item> itens = tradutor.traduzir(bruto.corpo());
        Set<SituacaoDoBruto> situacoes = EnumSet.noneOf(SituacaoDoBruto.class);
        for (int i = 0; i < itens.size(); i++) {
            situacoes.add(aplicar(bruto, i, itens.get(i)));
        }
        brutos.concluir(bruto.id(), resumir(situacoes));
    }

    private SituacaoDoBruto aplicar(EventoBruto bruto, int posicao, Item item) {
        return switch (item) {
            case Item.Recusado r -> revisar(bruto, posicao, r.motivo(), r.detalhe());
            case Item.Fato f when relogioDaOrigem.adiantado(f.evento().ocorridoEm(), bruto.recebidoEm()) ->
                    revisar(bruto, posicao, MotivoDaRevisao.HORARIO_FUTURO, f.evento().ocorridoEm().toString());
            case Item.Fato f -> switch (registrar.executar(f.eventoId(), f.evento(),
                    Origem.transportadora(bruto.transportadora(), bruto.id(), bruto.traceparent()))) {
                case GRAVADO -> SituacaoDoBruto.APLICADO;
                case REPETIDO -> SituacaoDoBruto.REPETIDO;
                case ENVIO_DESCONHECIDO -> revisar(bruto, posicao, MotivoDaRevisao.ENVIO_DESCONHECIDO, f.evento().envioId());
            };
        };
    }

    private SituacaoDoBruto revisar(EventoBruto bruto, int posicao, MotivoDaRevisao motivo, String detalhe) {
        brutos.mandarParaRevisao(bruto.id(), posicao, motivo, detalhe);
        return SituacaoDoBruto.REVISAO;
    }

    /** Um item em revisão marca o evento inteiro; sem revisão, basta um fato novo para ele contar como aplicado. */
    private static SituacaoDoBruto resumir(Set<SituacaoDoBruto> situacoes) {
        if (situacoes.contains(SituacaoDoBruto.REVISAO)) {
            return SituacaoDoBruto.REVISAO;
        }
        return situacoes.contains(SituacaoDoBruto.APLICADO) ? SituacaoDoBruto.APLICADO : SituacaoDoBruto.REPETIDO;
    }
}
