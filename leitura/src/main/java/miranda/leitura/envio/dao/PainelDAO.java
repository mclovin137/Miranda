package miranda.leitura.envio.dao;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import miranda.contratos.Envio;
import miranda.contratos.EventoPublicado;
import miranda.leitura.envio.dominio.Busca;
import miranda.leitura.envio.dominio.EnvioNoPainel;
import miranda.leitura.envio.dominio.FatoNaLinha;
import miranda.leitura.envio.dominio.Projecao;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * Repetir ou trocar a ordem dos fatos não muda o resultado final: a linha do tempo é única por versão, e o estado
 * só avança para uma versão maior.
 */
@Repository
public class PainelDAO {

    private static final long TRAVA = 0x4d_49_52_03L;

    private final JdbcClient jdbc;

    PainelDAO(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Falso se o fato já estava na linha do tempo. */
    public boolean incluirNaLinha(EventoPublicado e) {
        return jdbc.sql("""
                insert into linha_do_tempo (envio_id, versao, tipo, ocorrido_em, tardio, status, dados)
                values (?, ?, ?, ?, ?, ?, ?::jsonb) on conflict do nothing""")
                .params(e.envioId(), e.versao(), e.tipo(), e.ocorridoEm().atOffset(ZoneOffset.UTC), e.tardio(), e.status().name(), e.dados())
                .update() == 1;
    }

    public void atualizar(Projecao p) {
        EventoPublicado e = p.evento();
        jdbc.sql("""
                insert into painel_envio as p (envio_id, transportadora, cidade_destino, status, tentativas, ultimo_evento_em, versao)
                values (:id, :transportadora, :cidade, :status, :tentativas, :quando::timestamptz, :versao)
                on conflict (envio_id) do update set
                    transportadora = coalesce(excluded.transportadora, p.transportadora),
                    cidade_destino = coalesce(excluded.cidade_destino, p.cidade_destino),
                    status = case when excluded.versao > p.versao then excluded.status else p.status end,
                    tentativas = greatest(excluded.tentativas, p.tentativas),
                    ultimo_evento_em = greatest(excluded.ultimo_evento_em, p.ultimo_evento_em),
                    versao = greatest(excluded.versao, p.versao)""")
                .param("id", e.envioId())
                .param("transportadora", p.transportadora())
                .param("cidade", p.cidadeDestino())
                .param("status", e.status().name())
                .param("tentativas", e.tentativas())
                .param("quando", p.ultimoEventoEm() == null ? null : p.ultimoEventoEm().toString())
                .param("versao", e.versao())
                .update();
    }

    public List<EnvioNoPainel> buscar(Busca b, int limite) {
        return jdbc.sql("""
                select * from painel_envio
                where envio_id like :numero and envio_id > :apos
                  and (:cidade = '%' or lower(cidade_destino) like :cidade)
                  and (:status::text is null or status = :status)
                order by envio_id limit :limite""")
                .param("numero", comecaCom(b.numero()))
                .param("cidade", comecaCom(b.cidade()))
                .param("status", b.status() == null ? null : b.status().name())
                .param("apos", b.apos()).param("limite", limite)
                .query(PainelDAO::lerEnvio).list();
    }

    public Optional<EnvioNoPainel> ler(String envioId) {
        return jdbc.sql("select * from painel_envio where envio_id = ?").param(envioId).query(PainelDAO::lerEnvio).optional();
    }

    public List<FatoNaLinha> linhaDoTempo(String envioId) {
        return jdbc.sql("""
                select versao, tipo, ocorrido_em, tardio, status, dados::text as dados
                from linha_do_tempo where envio_id = ? order by versao""").param(envioId)
                .query((rs, i) -> new FatoNaLinha(rs.getLong("versao"), rs.getString("tipo"),
                        rs.getObject("ocorrido_em", OffsetDateTime.class).toInstant(), rs.getBoolean("tardio"),
                        Envio.Status.valueOf(rs.getString("status")), rs.getString("dados"))).list();
    }

    /** Uma reconstrução por vez, e nenhum consumidor grava enquanto ela dura. Vale até o fim da transação. */
    public void travarParaReconstruir() {
        jdbc.sql("select pg_advisory_xact_lock(?)").param(TRAVA).query(rs -> { });
    }

    /** Consumidores dividem a trava entre si e esperam se houver reconstrução em curso. */
    public void esperarReconstrucao() {
        jdbc.sql("select pg_advisory_xact_lock_shared(?)").param(TRAVA).query(rs -> { });
    }

    public void esvaziar() {
        jdbc.sql("delete from linha_do_tempo").update();
        jdbc.sql("delete from painel_envio").update();
    }

    public void apagarSemNovidade(Duration idade) {
        jdbc.sql("""
                delete from painel_envio p where not exists (
                    select 1 from linha_do_tempo l where l.envio_id = p.envio_id and l.projetado_em > now() - make_interval(secs => ?))""")
                .param((double) idade.toSeconds()).update();
        jdbc.sql("delete from linha_do_tempo l where not exists (select 1 from painel_envio p where p.envio_id = l.envio_id)").update();
    }

    private static String comecaCom(String texto) {
        return texto.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
    }

    private static EnvioNoPainel lerEnvio(ResultSet rs, int linha) throws SQLException {
        OffsetDateTime ultimo = rs.getObject("ultimo_evento_em", OffsetDateTime.class);
        return new EnvioNoPainel(rs.getString("envio_id"), rs.getString("transportadora"), rs.getString("cidade_destino"),
                Envio.Status.valueOf(rs.getString("status")), rs.getInt("tentativas"), ultimo == null ? null : ultimo.toInstant());
    }
}
