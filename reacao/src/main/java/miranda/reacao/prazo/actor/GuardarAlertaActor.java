package miranda.reacao.prazo.actor;

import miranda.reacao.prazo.dao.AlertaDAO;
import miranda.reacao.prazo.dominio.Alerta;
import org.springframework.stereotype.Component;

@Component
public class GuardarAlertaActor {

    private final AlertaDAO alertas;

    GuardarAlertaActor(AlertaDAO alertas) {
        this.alertas = alertas;
    }

    public void executar(Alerta alerta) {
        alertas.guardar(alerta);
    }
}
