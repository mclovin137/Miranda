package miranda.envios.outbox.actor;

import java.util.List;
import java.util.Objects;
import miranda.envios.outbox.dao.OutboxDAO;
import miranda.envios.outbox.dominio.Pendente;
import miranda.envios.outbox.integracao.PublicadorKafka;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Lê a outbox em ordem e publica. Marca como publicado só depois da confirmação do broker: uma queda entre as
 * duas coisas repete a mensagem, nunca a perde. Quem consome descarta a repetição.
 */
@Component
public class PublicarPendentesActor {

    private final OutboxDAO outbox;
    private final PublicadorKafka publicador;
    private final TransactionTemplate transacao;
    private final int lote;

    public PublicarPendentesActor(OutboxDAO outbox, PublicadorKafka publicador, TransactionTemplate transacao, @Value("${miranda.outbox.lote}") int lote) {
        this.outbox = outbox;
        this.publicador = publicador;
        this.transacao = transacao;
        this.lote = lote;
    }

    /** @return quantos eventos foram publicados; para na primeira falha e deixa o resto para a próxima chamada */
    public int executar() {
        int total = 0;
        int publicados;
        do {
            publicados = Objects.requireNonNull(transacao.execute(t -> publicarLote()));
            total += publicados;
        } while (publicados == lote);
        return total;
    }

    private int publicarLote() {
        List<Long> confirmados = publicador.publicar(outbox.travarPendentes(lote)).stream().map(Pendente::sequencia).toList();
        outbox.marcarPublicados(confirmados);
        return confirmados.size();
    }
}
