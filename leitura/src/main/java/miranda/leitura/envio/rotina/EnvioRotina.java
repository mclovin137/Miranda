package miranda.leitura.envio.rotina;

import miranda.contratos.EventoPublicado;
import miranda.leitura.comum.Cabecalhos;
import miranda.leitura.envio.actor.LimparPainelActor;
import miranda.leitura.envio.actor.ProjetarFatoActor;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
class EnvioRotina {

    private final ProjetarFatoActor projetar;
    private final LimparPainelActor limpar;

    EnvioRotina(ProjetarFatoActor projetar, LimparPainelActor limpar) {
        this.projetar = projetar;
        this.limpar = limpar;
    }

    @KafkaListener(topics = EventoPublicado.TOPICO, concurrency = "3")
    void receber(ConsumerRecord<String, String> mensagem) {
        projetar.receber(EventoPublicado.de(Cabecalhos.ler(mensagem), mensagem.value()));
    }

    @Scheduled(cron = "0 45 3 * * *")
    void limpar() {
        limpar.executar();
    }
}
