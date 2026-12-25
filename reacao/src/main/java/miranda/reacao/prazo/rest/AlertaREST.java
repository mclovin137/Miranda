package miranda.reacao.prazo.rest;

import java.util.List;
import miranda.reacao.prazo.actor.ConsultarAlertasActor;
import miranda.reacao.prazo.dto.AlertaDTO;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
class AlertaREST {

    private final ConsultarAlertasActor consultar;

    AlertaREST(ConsultarAlertasActor consultar) {
        this.consultar = consultar;
    }

    @GetMapping("/api/alertas")
    List<AlertaDTO> doEnvio(@RequestParam String envio) {
        return consultar.executar(envio);
    }
}
