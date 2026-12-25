package miranda.envios.historico.rest;

import java.util.List;
import miranda.contratos.EventoPublicado;
import miranda.envios.historico.actor.ConsultarHistoricoActor;
import miranda.envios.historico.dto.FatoGravadoDTO;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** O formato é o do evento publicado no Kafka, que já é contrato em {@code contratos}. */
@RestController
class HistoricoREST {

    private final ConsultarHistoricoActor consultar;

    HistoricoREST(ConsultarHistoricoActor consultar) {
        this.consultar = consultar;
    }

    @GetMapping("/envios/{id}/historico")
    List<EventoPublicado> doEnvio(@PathVariable String id) {
        return consultar.doEnvio(id);
    }

    @GetMapping("/interno/historico")
    List<FatoGravadoDTO> pagina(@RequestParam(defaultValue = "0") long apos, @RequestParam(defaultValue = "1000") int limite) {
        return consultar.pagina(apos, limite);
    }
}
