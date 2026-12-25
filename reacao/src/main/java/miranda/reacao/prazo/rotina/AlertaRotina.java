package miranda.reacao.prazo.rotina;

import miranda.reacao.prazo.actor.GuardarAlertaActor;
import miranda.reacao.prazo.integracao.MonitorDePrazo;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
class AlertaRotina {

    private final GuardarAlertaActor guardar;

    AlertaRotina(GuardarAlertaActor guardar) {
        this.guardar = guardar;
    }

    @KafkaListener(topics = MonitorDePrazo.TOPICO_DE_ALERTAS, groupId = "alertas")
    void guardar(String json) {
        guardar.executar(MonitorDePrazo.lerAlerta(json));
    }
}
