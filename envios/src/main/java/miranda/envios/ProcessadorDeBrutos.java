package miranda.envios;

import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;
import miranda.envios.Tradutor.Item;
import miranda.envios.Tradutor.Motivo;
import miranda.envios.historico.actor.RegistrarFatoActor;
import miranda.envios.historico.dominio.Origem;
import miranda.envios.historico.dominio.ResultadoDoRegistro;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.NonTransientDataAccessException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Aplica os eventos brutos na ordem de chegada, um por transação. A trava consultiva deixa um só processador
 * ativo mesmo com duas instâncias; se ele cair, a transação desfaz e outro recomeça do mesmo evento.
 */
@Component
class ProcessadorDeBrutos {
    private static final Logger LOG = LoggerFactory.getLogger(ProcessadorDeBrutos.class);
    private static final long TRAVA = 0x4d_49_52_01L;
    private static final Duration FOLGA_DO_RELOGIO = Duration.ofHours(24);

    private record Bruto(long id, String transportadora, byte[] corpo, Instant recebidoEm, String traceparent) {}

    private final JdbcClient jdbc;
    private final TransactionTemplate transacao;
    private final RegistrarFatoActor registrar;
    private final Map<String, Tradutor> tradutores;

    ProcessadorDeBrutos(JdbcClient jdbc, TransactionTemplate transacao, RegistrarFatoActor registrar, List<Tradutor> tradutores) {
        this.jdbc = jdbc;
        this.transacao = transacao;
        this.registrar = registrar;
        this.tradutores = tradutores.stream().collect(Collectors.toMap(Tradutor::transportadora, Function.identity()));
    }

    /** @return quantos eventos brutos foram processados até a fila esvaziar ou outra instância assumir */
    int processarPendentes() {
        int processados = 0;
        while (processarUm()) {
            processados++;
        }
        return processados;
    }

    private boolean processarUm() {
        Bruto[] atual = new Bruto[1];
        try {
            return Boolean.TRUE.equals(transacao.execute(t -> {
                Optional<Bruto> bruto = proximo();
                bruto.ifPresent(b -> {
                    atual[0] = b;
                    aplicar(b);
                });
                return bruto.isPresent();
            }));
        } catch (NonTransientDataAccessException | IllegalArgumentException | IllegalStateException e) {
            if (atual[0] == null) {
                throw e;
            }
            // Erro que se repetiria para sempre: tira o evento da frente da fila e guarda para análise.
            LOG.error("evento bruto {} foi para revisão", atual[0].id(), e);
            transacao.executeWithoutResult(t -> {
                revisar(atual[0], 0, Motivo.ERRO_INTERNO, e.getClass().getSimpleName());
                concluir(atual[0], "REVISAO");
            });
            return true;
        }
    }

    private Optional<Bruto> proximo() {
        if (!jdbc.sql("select pg_try_advisory_xact_lock(?)").param(TRAVA).query(Boolean.class).single()) {
            return Optional.empty();
        }
        return jdbc.sql("""
                select id, transportadora, corpo, recebido_em, traceparent from evento_bruto
                where situacao = 'PENDENTE' order by id limit 1 for update""")
                .query((rs, i) -> new Bruto(rs.getLong("id"), rs.getString("transportadora"), rs.getBytes("corpo"),
                        rs.getObject("recebido_em", OffsetDateTime.class).toInstant(), rs.getString("traceparent")))
                .optional();
    }

    private void aplicar(Bruto bruto) {
        Tradutor tradutor = tradutores.get(bruto.transportadora());
        if (tradutor == null) {
            throw new IllegalStateException("sem tradutor para " + bruto.transportadora());
        }
        List<Item> itens = tradutor.traduzir(bruto.corpo());
        boolean revisao = false;
        boolean gravou = false;
        for (int i = 0; i < itens.size(); i++) {
            switch (itens.get(i)) {
                case Item.Recusado r -> {
                    revisar(bruto, i, r.motivo(), r.detalhe());
                    revisao = true;
                }
                case Item.Fato f when f.evento().ocorridoEm().isAfter(bruto.recebidoEm().plus(FOLGA_DO_RELOGIO)) -> {
                    // Aceitar travaria o relógio do envio no futuro e tornaria tardio tudo o que viesse depois.
                    revisar(bruto, i, Motivo.HORARIO_FUTURO, f.evento().ocorridoEm().toString());
                    revisao = true;
                }
                case Item.Fato f -> {
                    ResultadoDoRegistro r = registrar.executar(f.eventoId(), f.evento(),
                            Origem.transportadora(bruto.transportadora(), bruto.id(), bruto.traceparent()));
                    if (r == ResultadoDoRegistro.ENVIO_DESCONHECIDO) {
                        revisar(bruto, i, Motivo.ENVIO_DESCONHECIDO, f.evento().envioId());
                        revisao = true;
                    }
                    gravou |= r == ResultadoDoRegistro.GRAVADO;
                }
            }
        }
        concluir(bruto, revisao ? "REVISAO" : gravou ? "APLICADO" : "REPETIDO");
    }

    private void revisar(Bruto bruto, int item, Motivo motivo, String detalhe) {
        jdbc.sql("insert into evento_revisao (evento_bruto_id, item, motivo, detalhe) values (?, ?, ?, ?)")
                .params(bruto.id(), item, motivo.name(), detalhe).update();
    }

    private void concluir(Bruto bruto, String situacao) {
        jdbc.sql("update evento_bruto set situacao = ?, processado_em = now() where id = ?").params(situacao, bruto.id()).update();
    }
}
