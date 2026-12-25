package miranda.envios;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import miranda.contratos.Envio;
import miranda.contratos.EventoEnvio;
import miranda.contratos.EventoId;
import miranda.contratos.EventoPublicado;
import miranda.contratos.Eventos;
import miranda.envios.reentrega.actor.ReagirAoFatoActor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Único caminho de escrita do histórico. Trava a linha do envio, então fatos do mesmo envio entram um por vez. */
@Service
class EnvioServico {
    enum Resultado { GRAVADO, REPETIDO, ENVIO_DESCONHECIDO }

    /** De onde veio o fato. {@code transportadora} nula: fato criado pela própria Miranda. */
    record Origem(String nome, String transportadora, Long eventoBrutoId, String traceparent) {
        static Origem transportadora(String transportadora, long eventoBrutoId, String traceparent) {
            return new Origem("/transportadoras/" + transportadora, transportadora, eventoBrutoId, traceparent);
        }

        static Origem miranda(String modulo, String traceparent) {
            return new Origem("/miranda/" + modulo, null, null, traceparent);
        }
    }

    static final String COLUNAS = """
            envio_id, versao, evento_id, tipo, origem, payload::text as payload, tardio, status, tentativas, traceparent, ocorrido_em""";

    private final JdbcClient jdbc;

    private final ReagirAoFatoActor reagir;

    EnvioServico(JdbcClient jdbc, ReagirAoFatoActor reagir) {
        this.jdbc = jdbc;
        this.reagir = reagir;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    Resultado registrar(UUID eventoId, EventoEnvio evento, Origem origem) {
        Optional<String> dona = jdbc.sql("select transportadora from envio where id = ? for update")
                .param(evento.envioId()).query(String.class).optional();
        // Uma transportadora só fala dos próprios envios; para ela, o envio de outra não existe.
        if (dona.isEmpty() || origem.transportadora() != null && !origem.transportadora().equals(dona.get())) {
            return Resultado.ENVIO_DESCONHECIDO;
        }
        if (jdbc.sql("select exists (select 1 from envio_evento where evento_id = ?)").param(eventoId).query(Boolean.class).single()) {
            return Resultado.REPETIDO;
        }
        List<EventoEnvio> historico = historico(evento.envioId()).stream().map(EventoPublicado::evento).toList();
        Envio.Resultado r = Envio.reconstruir(evento.envioId(), historico).aplicar(evento);
        gravar(new EventoPublicado(eventoId, origem.nome(), Eventos.tipo(evento), evento.envioId(), evento.ocorridoEm(),
                r.envio().versao(), r.tardio(), r.envio().status(), r.envio().tentativas(), origem.traceparent(),
                Eventos.dados(evento)), origem.eventoBrutoId());
        // O id depende só do envio: o pedido de devolução sai uma vez, não importa quantas vezes a regra rode.
        reagir.executar(evento, r.envio(), r.tardio()).ifPresent(pedido -> registrar(
                EventoId.daOrigem("miranda-devolucao", pedido.envioId()), pedido, Origem.miranda("reentrega", origem.traceparent())));
        return Resultado.GRAVADO;
    }

    List<EventoPublicado> historico(String envioId) {
        return jdbc.sql("select " + COLUNAS + " from envio_evento where envio_id = ? order by versao")
                .param(envioId).query(EnvioServico::ler).list();
    }

    private void gravar(EventoPublicado e, Long eventoBrutoId) {
        jdbc.sql("""
                insert into envio_evento (envio_id, versao, evento_id, tipo, esquema_versao, origem, payload, tardio, status,
                                          tentativas, traceparent, ocorrido_em, evento_bruto_id)
                values (?, ?, ?, ?, ?, ?, ?::jsonb, ?, ?, ?, ?, ?, ?)""")
                .params(e.envioId(), e.versao(), e.id(), e.tipo(), Eventos.VERSAO_DO_ESQUEMA, e.origem(), e.dados(), e.tardio(),
                        e.status().name(), e.tentativas(), e.traceparent(), utc(e.ocorridoEm()), eventoBrutoId)
                .update();
        jdbc.sql("""
                insert into outbox (id, aggregateid, type, source, ocorrido_em, esquema, traceparent, payload, versao, tardio, status, tentativas)
                values (?, ?, ?, ?, ?, ?, ?, ?::jsonb, ?, ?, ?, ?)""")
                .params(e.id(), e.envioId(), e.tipo(), e.origem(), utc(e.ocorridoEm()), EventoPublicado.ESQUEMA, e.traceparent(),
                        e.dados(), e.versao(), e.tardio(), e.status().name(), e.tentativas())
                .update();
        jdbc.sql("update envio set versao = ? where id = ?").params(e.versao(), e.envioId()).update();
    }

    static OffsetDateTime utc(Instant instante) {
        return instante.atOffset(ZoneOffset.UTC);
    }

    static EventoPublicado ler(ResultSet rs, int linha) throws SQLException {
        return new EventoPublicado(rs.getObject("evento_id", UUID.class), rs.getString("origem"), rs.getString("tipo"),
                rs.getString("envio_id"), rs.getObject("ocorrido_em", OffsetDateTime.class).toInstant(), rs.getLong("versao"),
                rs.getBoolean("tardio"), Envio.Status.valueOf(rs.getString("status")), rs.getInt("tentativas"),
                rs.getString("traceparent"), rs.getString("payload"));
    }
}
