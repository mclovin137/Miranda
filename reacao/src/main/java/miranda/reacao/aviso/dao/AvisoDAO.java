package miranda.reacao.aviso.dao;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import miranda.reacao.aviso.dominio.Aviso;
import miranda.reacao.aviso.dominio.AvisoEmRevisao;
import miranda.reacao.aviso.dominio.AvisoNoPainel;
import miranda.reacao.aviso.dominio.SituacaoDoAviso;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class AvisoDAO {

    private final JdbcClient jdbc;

    AvisoDAO(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Falso se este evento já passou por aqui. */
    public boolean marcarVisto(UUID eventoId) {
        return jdbc.sql("insert into inbox (consumidor, evento_id) values ('notificador', ?) on conflict do nothing").param(eventoId).update() == 1;
    }

    public void criar(UUID eventoId, String canal, String envioId, String tipo) {
        jdbc.sql("insert into aviso (evento_id, canal, envio_id, tipo) values (?, ?, ?, ?) on conflict do nothing")
                .params(eventoId, canal, envioId, tipo).update();
    }

    /** Cada aviso tem um dono por vez. Outro processo pula a linha e pega a seguinte. */
    public Optional<Aviso> reservar() {
        return jdbc.sql("""
                update aviso set situacao = 'ENVIANDO', tentativas = tentativas + 1, atualizado_em = now()
                where id = (select id from aviso where situacao = 'PENDENTE' and disponivel_em <= now()
                            order by disponivel_em, id limit 1 for update skip locked)
                returning id, envio_id, tipo, tentativas""").query(Aviso.class).optional();
    }

    public void adiar(long id, Duration espera, String motivo) {
        jdbc.sql("""
                update aviso set situacao = 'PENDENTE', atualizado_em = now(), motivo = left(?, 200),
                       disponivel_em = now() + make_interval(secs => ?)
                where id = ? and situacao = 'ENVIANDO'""").params(motivo, (double) espera.toMillis() / 1000, id).update();
    }

    public void encerrar(long id, SituacaoDoAviso situacao, String motivo) {
        jdbc.sql("update aviso set situacao = ?, motivo = left(?, 200), atualizado_em = now() where id = ? and situacao = 'ENVIANDO'")
                .params(situacao.name(), motivo, id).update();
    }

    public void separarAbandonados(Duration abandono) {
        jdbc.sql("""
                update aviso set situacao = 'REVISAO', atualizado_em = now(), motivo = 'o processo caiu durante o envio'
                where situacao = 'ENVIANDO' and atualizado_em < now() - make_interval(secs => ?)""").param((double) abandono.toSeconds()).update();
    }

    /** Falso se o aviso não estava em revisão. */
    public boolean liberarDaRevisao(long id) {
        return jdbc.sql("""
                update aviso set situacao = 'PENDENTE', tentativas = 0, disponivel_em = now(), atualizado_em = now(), motivo = null
                where id = ? and situacao = 'REVISAO'""").param(id).update() == 1;
    }

    public List<AvisoNoPainel> doEnvio(String envioId, int limite) {
        return jdbc.sql("select tipo, situacao, atualizado_em from aviso where envio_id = ? order by id limit ?").params(envioId, limite)
                .query((rs, i) -> new AvisoNoPainel(rs.getString("tipo"), rs.getString("situacao"),
                        rs.getObject("atualizado_em", OffsetDateTime.class).toInstant())).list();
    }

    public List<AvisoEmRevisao> emRevisao(int limite) {
        return jdbc.sql("select id, envio_id, tipo, tentativas, motivo from aviso where situacao = 'REVISAO' order by id limit ?").param(limite)
                .query(AvisoEmRevisao.class).list();
    }
}
