package miranda.reacao;

import java.time.Duration;
import java.util.Optional;
import miranda.reacao.Canal.Aviso;
import miranda.reacao.configuracao.Configuracao;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/**
 * Reserva, envia e confirma, cada passo na própria transação. Se o processo cair entre a reserva e a confirmação,
 * ninguém sabe se o aviso saiu: ele vai para revisão em vez de ser repetido.
 */
@Component
class EnviadorDeAvisos {
    private static final Logger LOG = LoggerFactory.getLogger(EnviadorDeAvisos.class);

    private final JdbcClient jdbc;
    private final Canal canal;
    private final Configuracao.Avisos config;

    EnviadorDeAvisos(JdbcClient jdbc, Canal canal, Configuracao configuracao) {
        this.jdbc = jdbc;
        this.canal = canal;
        this.config = configuracao.avisos();
    }

    int enviarPendentes() {
        separarAbandonados();
        int enviados = 0;
        Optional<Aviso> aviso;
        while ((aviso = reservar()).isPresent()) {
            enviar(aviso.get());
            enviados++;
        }
        return enviados;
    }

    private Optional<Aviso> reservar() {
        return jdbc.sql("""
                update aviso set situacao = 'ENVIANDO', tentativas = tentativas + 1, atualizado_em = now()
                where id = (select id from aviso where situacao = 'PENDENTE' and disponivel_em <= now()
                            order by disponivel_em, id limit 1 for update skip locked)
                returning id, envio_id, tipo, tentativas""").query(Aviso.class).optional();
    }

    private void enviar(Aviso aviso) {
        try {
            canal.enviar(aviso);
        } catch (Canal.NaoEnviado e) {
            if (aviso.tentativas() >= config.tentativas()) {
                encerrar(aviso.id(), "REVISAO", "tentativas esgotadas: " + e.getMessage());
            } else {
                Duration espera = config.espera().multipliedBy(1L << (aviso.tentativas() - 1));
                jdbc.sql("""
                        update aviso set situacao = 'PENDENTE', atualizado_em = now(), motivo = left(?, 200),
                               disponivel_em = now() + make_interval(secs => ?)
                        where id = ? and situacao = 'ENVIANDO'""")
                        .params(e.getMessage(), (double) espera.toMillis() / 1000, aviso.id()).update();
            }
            return;
        } catch (RuntimeException e) {
            LOG.error("não há como saber se o aviso {} saiu", aviso.id(), e);
            encerrar(aviso.id(), "REVISAO", "resultado desconhecido: " + e.getClass().getSimpleName());
            return;
        }
        encerrar(aviso.id(), "ENVIADO", null);
    }

    private void separarAbandonados() {
        jdbc.sql("""
                update aviso set situacao = 'REVISAO', atualizado_em = now(), motivo = 'o processo caiu durante o envio'
                where situacao = 'ENVIANDO' and atualizado_em < now() - make_interval(secs => ?)""")
                .param((double) config.abandono().toSeconds()).update();
    }

    private void encerrar(long id, String situacao, String motivo) {
        jdbc.sql("update aviso set situacao = ?, motivo = left(?, 200), atualizado_em = now() where id = ? and situacao = 'ENVIANDO'")
                .params(situacao, motivo, id).update();
    }
}
