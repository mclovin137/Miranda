package miranda.reacao.prazo.actor;

import java.util.List;
import miranda.reacao.prazo.dao.AlertaDAO;
import miranda.reacao.prazo.dto.AlertaDTO;
import org.springframework.stereotype.Component;

@Component
public class ConsultarAlertasActor {

    private static final int LIMITE = 100;

    private final AlertaDAO alertas;

    ConsultarAlertasActor(AlertaDAO alertas) {
        this.alertas = alertas;
    }

    public List<AlertaDTO> executar(String envioId) {
        return alertas.doEnvio(envioId, LIMITE).stream().map(a -> new AlertaDTO(a.status(), a.desde(), a.criadoEm())).toList();
    }
}
