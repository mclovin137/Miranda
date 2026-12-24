package miranda.fluxo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import miranda.simulador.Simulador;
import org.junit.jupiter.api.Test;

/** Primeira partida com o Kafka fora do ar: a recepção funciona, e o resto se acerta sozinho quando ele volta. */
class PartidaIT {
    @Test
    void enviosSobeERecebeSemKafka() throws Exception {
        List<Simulador.Chamada> lote = new Simulador(new Simulador.Config(3, 10, 0.1, 0.1, 0.1)).gerar();
        try (Ambiente sistema = new Ambiente(Map.of(Ambiente.SEM_KAFKA, "sim"), "envios")) {
            assertThat(sistema.kafka.vivo()).isFalse();
            sistema.cadastrar(lote);
            lote.forEach(c -> assertThat(sistema.webhook(c)).isEqualTo(202));
            await().atMost(Duration.ofSeconds(30)).until(() -> sistema.contar("envios", "evento_bruto where situacao = 'PENDENTE'") == 0);
            assertThat(sistema.contar("envios", "outbox where publicado_em is not null")).isZero();
            sistema.kafka.iniciar();
            await().atMost(Duration.ofSeconds(60)).until(() -> sistema.contar("envios", "outbox where publicado_em is null") == 0);
        }
    }
}
