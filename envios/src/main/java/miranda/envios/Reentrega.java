package miranda.envios;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import miranda.contratos.Envio;
import miranda.contratos.EventoEnvio;
import miranda.contratos.EventoEnvio.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Coordena o que acontece depois de uma ocorrência. Roda na transação do fato, então fato e prazo entram juntos.
 * O prazo fica no banco: reiniciar a aplicação não perde nem reinicia a contagem.
 */
@Component
class Reentrega {
    private static final Logger LOG = LoggerFactory.getLogger(Reentrega.class);

    @ConfigurationProperties("miranda.reentrega")
    record Prazos(Duration novaTentativa, Duration devolucao) {}

    record Pendencia(String envioId, String etapa, Instant prazo, Instant escaladaEm) {}

    private final JdbcClient jdbc;
    private final Prazos prazos;
    private final Clock relogio;

    Reentrega(JdbcClient jdbc, Prazos prazos, Clock relogio) {
        this.jdbc = jdbc;
        this.prazos = prazos;
        this.relogio = relogio;
    }

    /** @return o pedido de devolução a gravar, quando a terceira tentativa falha */
    @Transactional(propagation = Propagation.MANDATORY)
    public Optional<EventoEnvio> reagir(EventoEnvio evento, Envio envio, boolean tardio) {
        if (envio.status().finalizado()) {
            mudar(envio.id(), "CONCLUIDA", null, false);
            return Optional.empty();
        }
        if (envio.devePedirDevolucao()) {
            return Optional.of(new DevolucaoSolicitada(envio.id(), relogio.instant().truncatedTo(ChronoUnit.MICROS)));
        }
        if (evento instanceof DevolucaoSolicitada) {
            mudar(envio.id(), "AGUARDANDO_DEVOLUCAO", prazos.devolucao(), true);
        } else if (!tardio && !envio.devolucaoSolicitada()) {
            if (evento instanceof Ocorrencia o && o.motivo().contaTentativa()) {
                mudar(envio.id(), "AGUARDANDO_TENTATIVA", prazos.novaTentativa(), true);
            } else if (evento instanceof SaiuParaEntrega) {
                mudar(envio.id(), "TENTATIVA_EM_CURSO", null, false);
            }
        }
        return Optional.empty();
    }

    /** @return quantos prazos venceram e foram passados ao atendimento agora */
    int escalarVencidos() {
        List<String> vencidos = jdbc.sql("""
                update saga_reentrega set escalada_em = ?, atualizada_em = now()
                where escalada_em is null and prazo <= ? returning envio_id""")
                .params(EnvioServico.utc(relogio.instant()), EnvioServico.utc(relogio.instant())).query(String.class).list();
        vencidos.forEach(id -> LOG.warn("prazo de reentrega vencido no envio {}", id));
        return vencidos.size();
    }

    List<Pendencia> pendencias() {
        return jdbc.sql("select envio_id, etapa, prazo, escalada_em from saga_reentrega where escalada_em is not null order by prazo limit 200")
                .query((rs, i) -> new Pendencia(rs.getString("envio_id"), rs.getString("etapa"),
                        rs.getObject("prazo", OffsetDateTime.class).toInstant(), rs.getObject("escalada_em", OffsetDateTime.class).toInstant()))
                .list();
    }

    /** Sem {@code criar}, só atualiza saga existente: a maioria dos envios nunca tem ocorrência. */
    private void mudar(String envioId, String etapa, Duration prazo, boolean criar) {
        OffsetDateTime limite = prazo == null ? null : EnvioServico.utc(relogio.instant().plus(prazo));
        String sql = criar
                ? """
                  insert into saga_reentrega (etapa, prazo, envio_id) values (?, ?::timestamptz, ?)
                  on conflict (envio_id) do update set etapa = excluded.etapa, prazo = excluded.prazo, escalada_em = null, atualizada_em = now()"""
                : "update saga_reentrega set etapa = ?, prazo = ?::timestamptz, escalada_em = null, atualizada_em = now() where envio_id = ?";
        jdbc.sql(sql).params(etapa, limite, envioId).update();
    }

    @RestController
    static class Consulta {
        private final Reentrega reentrega;

        Consulta(Reentrega reentrega) {
            this.reentrega = reentrega;
        }

        @GetMapping("/interno/reentregas/vencidas")
        ResponseEntity<List<Pendencia>> vencidas() {
            return ResponseEntity.status(HttpStatus.OK).body(reentrega.pendencias());
        }
    }
}
