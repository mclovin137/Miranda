package miranda.envios.reentrega.rest;

import java.util.List;
import miranda.envios.reentrega.actor.ListarVencidasActor;
import miranda.envios.reentrega.dto.PendenciaDTO;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
class ReentregaREST {

    private final ListarVencidasActor listar;

    ReentregaREST(ListarVencidasActor listar) {
        this.listar = listar;
    }

    @GetMapping("/interno/reentregas/vencidas")
    List<PendenciaDTO> vencidas() {
        return listar.executar();
    }
}
