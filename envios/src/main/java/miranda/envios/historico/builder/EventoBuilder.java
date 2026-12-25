package miranda.envios.historico.builder;

import java.util.UUID;
import miranda.contratos.Envio;
import miranda.contratos.EventoEnvio;
import miranda.contratos.EventoPublicado;
import miranda.contratos.Eventos;
import miranda.envios.historico.dominio.Origem;
import org.springframework.stereotype.Component;

@Component
public class EventoBuilder {

    /** O fato mais o estado em que ele deixou o envio. */
    public EventoPublicado montar(UUID eventoId, EventoEnvio evento, Origem origem, Envio.Resultado r) {
        return new EventoPublicado(eventoId, origem.nome(), Eventos.tipo(evento), evento.envioId(), evento.ocorridoEm(), r.envio().versao(),
                r.tardio(), r.envio().status(), r.envio().tentativas(), origem.traceparent(), Eventos.dados(evento));
    }
}
