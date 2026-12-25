package miranda.envios.historico.actor;

import java.util.List;
import miranda.contratos.EventoPublicado;
import miranda.envios.comum.MotivoDaRecusa;
import miranda.envios.comum.Recusa;
import miranda.envios.historico.dao.HistoricoDAO;
import miranda.envios.historico.dto.FatoGravadoDTO;
import org.springframework.stereotype.Component;

@Component
public class ConsultarHistoricoActor {

    private static final int MAXIMO_POR_PAGINA = 5000;

    private final HistoricoDAO historico;

    ConsultarHistoricoActor(HistoricoDAO historico) {
        this.historico = historico;
    }

    public List<EventoPublicado> doEnvio(String envioId) {
        List<EventoPublicado> fatos = historico.listar(envioId);
        if (fatos.isEmpty()) {
            throw new Recusa(MotivoDaRecusa.NAO_ENCONTRADO, "envio não encontrado");
        }
        return fatos;
    }

    /** Todos os envios, na ordem de gravação, para reconstruir projeções sem passar pelo Kafka. */
    public List<FatoGravadoDTO> pagina(long apos, int limite) {
        return historico.pagina(apos, Math.clamp(limite, 1, MAXIMO_POR_PAGINA)).stream().map(f -> new FatoGravadoDTO(f.posicao(), f.evento())).toList();
    }
}
