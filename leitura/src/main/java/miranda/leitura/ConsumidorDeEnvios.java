package miranda.leitura;

import miranda.contratos.EventoPublicado;
import miranda.leitura.comum.Cabecalhos;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
class ConsumidorDeEnvios {

    private final Projecao projecao;
    private final Reconstrucao reconstrucao;

    ConsumidorDeEnvios(Projecao projecao, Reconstrucao reconstrucao) {
        this.projecao = projecao;
        this.reconstrucao = reconstrucao;
    }

    @KafkaListener(topics = EventoPublicado.TOPICO, concurrency = "3")
    @Transactional
    public void receber(ConsumerRecord<String, String> mensagem) {
        EventoPublicado evento = EventoPublicado.de(Cabecalhos.ler(mensagem), mensagem.value());
        reconstrucao.esperar();
        projecao.aplicar(evento);
    }
}
