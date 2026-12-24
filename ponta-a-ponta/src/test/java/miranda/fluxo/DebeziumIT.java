package miranda.fluxo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import miranda.simulador.Simulador;
import org.junit.jupiter.api.Test;

/** A mesma prova da publicação por consulta, com o Debezium lendo o log do PostgreSQL. */
class DebeziumIT {
    private static final String ESTADO = """
            select string_agg(concat_ws('|', envio_id, versao, tipo, tardio, status, extract(epoch from ocorrido_em)), E'\\n'
                              order by envio_id, versao) from %s""";

    @Test
    void trocarAPublicacaoNaoMudaOResultado() throws Exception {
        List<Simulador.Chamada> lote = new Simulador(new Simulador.Config(77, 60, 0.15, 0.10, 0.10)).gerar();
        try (Ambiente sistema = new Ambiente(Map.of("MIRANDA_OUTBOX_MODO", "debezium"), "envios", "leitura");
             Processo connect = sistema.iniciarDebezium()) {
            sistema.cadastrar(lote);
            for (int i = 0; i < lote.size(); i++) {
                if (i == lote.size() / 3) {
                    sistema.kafka.matar();
                } else if (i == lote.size() / 2) {
                    sistema.kafka.iniciar();
                    connect.matar(); // volta do último deslocamento gravado e repete o que já tinha enviado
                    connect.iniciar();
                }
                assertThat(sistema.webhook(lote.get(i))).isEqualTo(202);
            }
            await().atMost(Duration.ofSeconds(60)).until(() -> sistema.contar("envios", "evento_bruto where situacao = 'PENDENTE'") == 0);
            long fatos = sistema.contar("envios", "envio_evento");
            await().atMost(Duration.ofSeconds(120)).untilAsserted(() ->
                    assertThat(sistema.contar("leitura", "linha_do_tempo")).isEqualTo(fatos));
            assertThat(texto(sistema, "leitura", "linha_do_tempo")).isEqualTo(texto(sistema, "envios", "envio_evento"));
            assertThat(sistema.contar("leitura", "evento_ilegivel")).isZero();
            assertThat(sistema.contar("envios", "outbox where publicado_em is not null")).as("a consulta ficou desligada").isZero();
        }
    }

    private static String texto(Ambiente sistema, String app, String tabela) {
        return sistema.db(app).sql(ESTADO.formatted(tabela)).query(String.class).single();
    }
}
