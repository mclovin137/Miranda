package miranda.leitura;

import java.util.List;
import miranda.contratos.EventoPublicado;
import miranda.leitura.configuracao.Configuracao;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClient;

/**
 * Refaz a projeção a partir do histórico, sem Kafka e portanto sem avisos. Tudo acontece numa transação: o painel
 * continua mostrando a versão antiga até o fim, e uma falha no meio não muda nada. Os consumidores esperam; o que
 * chegar enquanto isso é aplicado depois, e a repetição é descartada pela versão.
 */
@Service
class Reconstrucao {
    private static final long TRAVA = 0x4d_49_52_03L;

    record FatoGravado(long posicao, EventoPublicado evento) {}

    private final JdbcClient jdbc;
    private final Projecao projecao;
    private final RestClient envios;

    Reconstrucao(JdbcClient jdbc, Projecao projecao, RestClient.Builder cliente, Configuracao configuracao) {
        this.jdbc = jdbc;
        this.projecao = projecao;
        this.envios = cliente.baseUrl(configuracao.enviosUrl())
                .defaultHeader("Authorization", "Bearer " + configuracao.tokenInterno()).build();
    }

    @Transactional
    public long reconstruir() {
        jdbc.sql("select pg_advisory_xact_lock(?)").param(TRAVA).query(rs -> { });
        jdbc.sql("delete from linha_do_tempo").update();
        jdbc.sql("delete from painel_envio").update();
        long posicao = 0;
        long total = 0;
        List<FatoGravado> pagina;
        while (!(pagina = pagina(posicao)).isEmpty()) {
            pagina.forEach(f -> projecao.aplicar(f.evento()));
            posicao = pagina.getLast().posicao();
            total += pagina.size();
        }
        return total;
    }

    /** Chamado por quem consome: divide a trava entre consumidores e espera se houver reconstrução em curso. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void esperar() {
        jdbc.sql("select pg_advisory_xact_lock_shared(?)").param(TRAVA).query(rs -> { });
    }

    private List<FatoGravado> pagina(long apos) {
        List<FatoGravado> pagina = envios.get().uri("/interno/historico?apos={apos}&limite=1000", apos).retrieve()
                .body(new ParameterizedTypeReference<>() {});
        if (pagina == null) {
            throw new IllegalStateException("envios devolveu histórico vazio sem lista");
        }
        return pagina;
    }
}
