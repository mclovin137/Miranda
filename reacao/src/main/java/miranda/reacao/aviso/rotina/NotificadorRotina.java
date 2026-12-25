package miranda.reacao.aviso.rotina;

import miranda.contratos.EventoPublicado;
import miranda.reacao.aviso.actor.CriarAvisoActor;
import miranda.reacao.comum.Cabecalhos;
import miranda.reacao.ilegivel.actor.GuardarIlegivelActor;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.annotation.BackOff;
import org.springframework.kafka.annotation.DltHandler;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.annotation.RetryableTopic;
import org.springframework.stereotype.Component;

/** As novas tentativas usam tópicos separados: aviso não depende de ordem, e um erro não segura os demais. */
@Component
class NotificadorRotina {

    private final CriarAvisoActor criar;
    private final GuardarIlegivelActor guardarIlegivel;

    NotificadorRotina(CriarAvisoActor criar, GuardarIlegivelActor guardarIlegivel) {
        this.criar = criar;
        this.guardarIlegivel = guardarIlegivel;
    }

    @RetryableTopic(attempts = "4", backOff = @BackOff(delayString = "${miranda.repeticao.espera-ms}", multiplier = 3),
            exclude = IllegalArgumentException.class, replicationFactor = "${miranda.kafka.replicas}", numPartitions = "3")
    @KafkaListener(topics = EventoPublicado.TOPICO, groupId = "notificador")
    void receber(ConsumerRecord<String, String> mensagem) {
        criar.executar(EventoPublicado.de(Cabecalhos.ler(mensagem), mensagem.value()));
    }

    @DltHandler
    void esgotou(ConsumerRecord<String, String> mensagem) {
        guardarIlegivel.executar(mensagem.key(), Cabecalhos.ler(mensagem), mensagem.value());
    }
}
