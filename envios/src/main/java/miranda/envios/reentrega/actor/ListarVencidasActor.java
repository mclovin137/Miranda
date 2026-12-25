package miranda.envios.reentrega.actor;

import java.util.List;
import miranda.envios.reentrega.dao.ReentregaDAO;
import miranda.envios.reentrega.dto.PendenciaDTO;
import org.springframework.stereotype.Component;

@Component
public class ListarVencidasActor {

    private static final int LIMITE = 200;

    private final ReentregaDAO reentregas;

    ListarVencidasActor(ReentregaDAO reentregas) {
        this.reentregas = reentregas;
    }

    public List<PendenciaDTO> executar() {
        return reentregas.escaladas(LIMITE).stream().map(p -> new PendenciaDTO(p.envioId(), p.etapa(), p.prazo(), p.escaladaEm())).toList();
    }
}
