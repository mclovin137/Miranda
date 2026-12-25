package miranda.envios.reentrega.actor;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import miranda.contratos.Envio;
import miranda.contratos.EventoEnvio;
import miranda.contratos.EventoEnvio.DevolucaoSolicitada;
import miranda.envios.reentrega.dao.ReentregaDAO;
import miranda.envios.reentrega.dominio.Mudanca;
import miranda.envios.reentrega.service.ReentregaService;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Coordena o que acontece depois de uma ocorrência. Roda na transação do fato, então fato e prazo entram juntos. */
@Component
public class ReagirAoFatoActor {

    private final ReentregaDAO reentregas;
    private final ReentregaService service;
    private final Clock relogio;

    ReagirAoFatoActor(ReentregaDAO reentregas, ReentregaService service, Clock relogio) {
        this.reentregas = reentregas;
        this.service = service;
        this.relogio = relogio;
    }

    /** @return o pedido de devolução a gravar, quando a terceira tentativa falha */
    @Transactional(propagation = Propagation.MANDATORY)
    public Optional<EventoEnvio> executar(EventoEnvio evento, Envio envio, boolean tardio) {
        if (envio.devePedirDevolucao()) {
            return Optional.of(new DevolucaoSolicitada(envio.id(), relogio.instant().truncatedTo(ChronoUnit.MICROS)));
        }
        service.decidir(evento, envio, tardio).ifPresent(m -> mudar(envio.id(), m));
        return Optional.empty();
    }

    private void mudar(String envioId, Mudanca m) {
        Instant prazo = m.prazo() == null ? null : relogio.instant().plus(m.prazo());
        if (m.criar()) {
            reentregas.criarOuMudar(envioId, m.etapa(), prazo);
        } else {
            reentregas.mudarSeExistir(envioId, m.etapa(), prazo);
        }
    }
}
