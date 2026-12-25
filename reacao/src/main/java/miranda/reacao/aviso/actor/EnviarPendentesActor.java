package miranda.reacao.aviso.actor;

import java.time.Duration;
import java.util.Optional;
import miranda.reacao.aviso.dao.AvisoDAO;
import miranda.reacao.aviso.dominio.Aviso;
import miranda.reacao.aviso.dominio.NaoEnviado;
import miranda.reacao.aviso.dominio.SituacaoDoAviso;
import miranda.reacao.aviso.integracao.ICanal;
import miranda.reacao.aviso.service.AvisoService;
import miranda.reacao.configuracao.Configuracao;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Reserva, envia e confirma, cada passo na própria transação. Se o processo cair entre a reserva e a confirmação,
 * ninguém sabe se o aviso saiu: ele vai para revisão em vez de ser repetido.
 */
@Component
public class EnviarPendentesActor {

    private static final Logger LOG = LoggerFactory.getLogger(EnviarPendentesActor.class);

    private final AvisoDAO avisos;
    private final AvisoService service;
    private final ICanal canal;
    private final Duration abandono;

    public EnviarPendentesActor(AvisoDAO avisos, AvisoService service, ICanal canal, Configuracao configuracao) {
        this.avisos = avisos;
        this.service = service;
        this.canal = canal;
        this.abandono = configuracao.avisos().abandono();
    }

    /** @return quantos avisos foram reservados, com ou sem sucesso no envio */
    public int executar() {
        avisos.separarAbandonados(abandono);
        int reservados = 0;
        Optional<Aviso> aviso;
        while ((aviso = avisos.reservar()).isPresent()) {
            enviar(aviso.get());
            reservados++;
        }
        return reservados;
    }

    private void enviar(Aviso aviso) {
        try {
            canal.enviar(aviso, service.texto(aviso));
        } catch (NaoEnviado e) {
            if (service.esgotou(aviso)) {
                avisos.encerrar(aviso.id(), SituacaoDoAviso.REVISAO, "tentativas esgotadas: " + e.getMessage());
            } else {
                avisos.adiar(aviso.id(), service.espera(aviso), e.getMessage());
            }
            return;
        } catch (RuntimeException e) {
            LOG.error("não há como saber se o aviso {} saiu", aviso.id(), e);
            avisos.encerrar(aviso.id(), SituacaoDoAviso.REVISAO, "resultado desconhecido: " + e.getClass().getSimpleName());
            return;
        }
        avisos.encerrar(aviso.id(), SituacaoDoAviso.ENVIADO, null);
    }
}
