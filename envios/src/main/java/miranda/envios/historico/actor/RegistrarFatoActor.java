package miranda.envios.historico.actor;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import miranda.contratos.Envio;
import miranda.contratos.EventoEnvio;
import miranda.contratos.EventoId;
import miranda.contratos.EventoPublicado;
import miranda.envios.envio.dao.EnvioDAO;
import miranda.envios.historico.builder.EventoBuilder;
import miranda.envios.historico.dao.HistoricoDAO;
import miranda.envios.historico.dominio.Origem;
import miranda.envios.historico.dominio.ResultadoDoRegistro;
import miranda.envios.outbox.dao.OutboxDAO;
import miranda.envios.reentrega.actor.ReagirAoFatoActor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Único caminho de escrita do histórico. Trava a linha do envio, então fatos do mesmo envio entram um por vez. */
@Component
public class RegistrarFatoActor {

    private final EnvioDAO envios;
    private final HistoricoDAO historico;
    private final OutboxDAO outbox;
    private final EventoBuilder builder;
    private final ReagirAoFatoActor reagir;

    RegistrarFatoActor(EnvioDAO envios, HistoricoDAO historico, OutboxDAO outbox, EventoBuilder builder, ReagirAoFatoActor reagir) {
        this.envios = envios;
        this.historico = historico;
        this.outbox = outbox;
        this.builder = builder;
        this.reagir = reagir;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public ResultadoDoRegistro executar(UUID eventoId, EventoEnvio evento, Origem origem) {
        Optional<String> dona = envios.travar(evento.envioId());
        if (dona.isEmpty() || !origem.podeFalarDe(dona.get())) {
            return ResultadoDoRegistro.ENVIO_DESCONHECIDO;
        }
        if (historico.existe(eventoId)) {
            return ResultadoDoRegistro.REPETIDO;
        }
        List<EventoEnvio> anteriores = historico.listar(evento.envioId()).stream().map(EventoPublicado::evento).toList();
        Envio.Resultado r = Envio.reconstruir(evento.envioId(), anteriores).aplicar(evento);
        EventoPublicado publicado = builder.montar(eventoId, evento, origem, r);
        historico.gravar(publicado, origem.eventoBrutoId());
        outbox.gravar(publicado);
        envios.mudarVersao(publicado.envioId(), publicado.versao());
        // O id depende só do envio: o pedido de devolução sai uma vez, não importa quantas vezes a regra rode.
        reagir.executar(evento, r.envio(), r.tardio()).ifPresent(pedido -> executar(
                EventoId.daOrigem("miranda-devolucao", pedido.envioId()), pedido, Origem.miranda("reentrega", origem.traceparent())));
        return ResultadoDoRegistro.GRAVADO;
    }
}
