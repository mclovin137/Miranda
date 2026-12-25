package miranda.envios.outbox.rotina;

import miranda.envios.outbox.actor.PublicarPendentesActor;
import miranda.envios.outbox.dominio.ModoDaOutbox;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.core.KafkaAdmin;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "miranda.agendamentos", havingValue = "true", matchIfMissing = true)
class OutboxRotina {

    private final PublicarPendentesActor publicar;
    private final KafkaAdmin admin;
    private final boolean publicarPorConsulta;
    private boolean topicoPronto;

    OutboxRotina(PublicarPendentesActor publicar, KafkaAdmin admin, @Value("${miranda.outbox.modo}") ModoDaOutbox modo) {
        this.publicar = publicar;
        this.admin = admin;
        this.publicarPorConsulta = modo == ModoDaOutbox.CONSULTA;
    }

    @Scheduled(fixedDelayString = "${miranda.outbox.intervalo}")
    void publicar() {
        // A aplicação pode ter subido com o Kafka fora do ar; nesse caso o tópico é criado quando ele voltar.
        topicoPronto = topicoPronto || admin.initialize();
        if (topicoPronto && publicarPorConsulta) {
            publicar.executar();
        }
    }
}
