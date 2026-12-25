package miranda.envios.bruto.dao;

import java.time.Duration;
import java.util.Optional;
import miranda.envios.bruto.dominio.EventoBruto;
import miranda.envios.bruto.dominio.MotivoDaRevisao;
import miranda.envios.bruto.dominio.SituacaoDoBruto;
import miranda.envios.bruto.dominio.WebhookRecebido;
import miranda.envios.comum.Instantes;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class EventoBrutoDAO {

    private static final long TRAVA = 0x4d_49_52_01L;

    private final JdbcClient jdbc;

    EventoBrutoDAO(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** A mesma requisição, capturada e reenviada, ocupa uma linha só. */
    public void gravar(WebhookRecebido w) {
        jdbc.sql("""
                insert into evento_bruto (transportadora, corpo, assinatura, assinado_em, traceparent)
                values (?, ?, ?, ?, ?) on conflict (transportadora, assinatura) do nothing""")
                .params(w.transportadora(), w.corpo(), w.assinatura(), Instantes.paraBanco(w.assinadoEm()), w.traceparent())
                .update();
    }

    /** Vazio também quando outra instância já está processando: a trava vale até o fim da transação. */
    public Optional<EventoBruto> travarProximo() {
        if (!jdbc.sql("select pg_try_advisory_xact_lock(?)").param(TRAVA).query(Boolean.class).single()) {
            return Optional.empty();
        }
        return jdbc.sql("""
                select id, transportadora, corpo, recebido_em, traceparent from evento_bruto
                where situacao = 'PENDENTE' order by id limit 1 for update""")
                .query((rs, i) -> new EventoBruto(rs.getLong("id"), rs.getString("transportadora"), rs.getBytes("corpo"),
                        Instantes.doBanco(rs, "recebido_em"), rs.getString("traceparent")))
                .optional();
    }

    public void mandarParaRevisao(long id, int item, MotivoDaRevisao motivo, String detalhe) {
        jdbc.sql("insert into evento_revisao (evento_bruto_id, item, motivo, detalhe) values (?, ?, ?, ?)").params(id, item, motivo.name(), detalhe).update();
    }

    public void concluir(long id, SituacaoDoBruto situacao) {
        jdbc.sql("update evento_bruto set situacao = ?, processado_em = now() where id = ?").params(situacao.name(), id).update();
    }

    /** O que está pendente ou em revisão fica. */
    public void apagarConcluidos(Duration idade) {
        jdbc.sql("delete from evento_bruto where situacao in ('APLICADO', 'REPETIDO') and processado_em < now() - make_interval(secs => ?)")
                .param((double) idade.toSeconds()).update();
    }
}
