package miranda.contratos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import miranda.contratos.Envio.Status;
import miranda.contratos.EventoEnvio.*;
import org.junit.jupiter.api.Test;

class EnvioTest {
    private static final Instant T0 = Instant.parse("2026-01-05T12:00:00Z");

    @Test
    void avancaMesmoPulandoEtapa() {
        assertThat(de(new Coletado("E", h(0)), new Entregue("E", h(1))).status()).isEqualTo(Status.ENTREGUE);
        assertThat(de(new SaiuParaEntrega("E", h(0)), new ChegouAoCentro("E", h(5), "x")).status()).isEqualTo(Status.NO_CENTRO);
        assertThat(de(ausente(0), new Entregue("E", h(1))).status()).isEqualTo(Status.ENTREGUE);
    }

    @Test
    void avariaEhOcorrenciaMasNaoContaTentativa() {
        Envio envio = de(new EmTransito("E", h(0), "x"), new Ocorrencia("E", h(1), Motivo.AVARIA));
        assertThat(envio.status()).isEqualTo(Status.COM_OCORRENCIA);
        assertThat(envio.tentativas()).isZero();
    }

    @Test
    void cadastroNaoAdiantaORelogioDosFatos() {
        Envio envio = de(new Registrado("E", h(100), "veloz", "Goiania"), new Coletado("E", h(0)));
        assertThat(envio.status()).isEqualTo(Status.COLETADO);
    }

    @Test
    void fatoAntigoEntraNoHistoricoSemVoltarOEstado() {
        Envio.Resultado r = de(new SaiuParaEntrega("E", h(5))).aplicar(new EmTransito("E", h(1), "x"));
        assertThat(r.tardio()).isTrue();
        assertThat(r.envio().status()).isEqualTo(Status.SAIU_PARA_ENTREGA);
        assertThat(r.envio().versao()).isEqualTo(2);
    }

    @Test
    void entregaFinalizaMesmoComRelogioAtrasado() {
        Envio.Resultado r = de(new SaiuParaEntrega("E", h(5))).aplicar(new Entregue("E", h(4)));
        assertThat(r.tardio()).isFalse();
        assertThat(r.envio().status()).isEqualTo(Status.ENTREGUE);
    }

    @Test
    void nadaMudaDepoisDoFim() {
        Envio.Resultado r = de(new Entregue("E", h(5))).aplicar(ausente(9));
        assertThat(r.tardio()).isTrue();
        assertThat(r.envio().status()).isEqualTo(Status.ENTREGUE);
        assertThat(r.envio().tentativas()).isZero();
    }

    @Test
    void terceiraFalhaPedeDevolucaoUmaVez() {
        assertThat(de(ausente(1), ausente(2)).devePedirDevolucao()).isFalse();
        Envio envio = de(ausente(1), ausente(2), ausente(3));
        assertThat(envio.devePedirDevolucao()).isTrue();
        Envio pedida = envio.aplicar(new DevolucaoSolicitada("E", h(4))).envio();
        assertThat(pedida.devePedirDevolucao()).isFalse();
        assertThat(pedida.status()).isEqualTo(Status.COM_OCORRENCIA);
    }

    @Test
    void recusaEventoDeOutroEnvio() {
        Envio envio = Envio.novo("E");
        assertThatThrownBy(() -> envio.aplicar(new Coletado("F", h(0)))).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void propriedadesValemParaQualquerSequencia() {
        Random r = new Random(7);
        for (int i = 0; i < 20_000; i++) {
            List<EventoEnvio> historico = new ArrayList<>();
            Envio envio = Envio.novo("E");
            int n = r.nextInt(12);
            for (int k = 1; k <= n; k++) {
                Envio antes = envio;
                historico.add(sortear(r));
                envio = envio.aplicar(historico.getLast()).envio();
                assertThat(envio.versao()).isEqualTo(k);
                assertThat(envio.ultimoFatoEm()).isAfterOrEqualTo(antes.ultimoFatoEm());
                if (antes.status().finalizado()) {
                    assertThat(envio.status()).isEqualTo(antes.status());
                }
            }
            assertThat(Envio.reconstruir("E", historico)).isEqualTo(envio);
        }
    }

    private static Instant h(int horas) { return T0.plusSeconds(horas * 3600L); }

    private static Ocorrencia ausente(int horas) { return new Ocorrencia("E", h(horas), Motivo.DESTINATARIO_AUSENTE); }

    private static Envio de(EventoEnvio... eventos) { return Envio.reconstruir("E", List.of(eventos)); }

    private static EventoEnvio sortear(Random r) {
        Instant t = h(r.nextInt(48));
        return switch (r.nextInt(9)) {
            case 0 -> new Coletado("E", t);
            case 1 -> new EmTransito("E", t, "x");
            case 2 -> new ChegouAoCentro("E", t, "x");
            case 3 -> new SaiuParaEntrega("E", t);
            case 4, 5 -> new Ocorrencia("E", t, Motivo.values()[r.nextInt(3)]);
            case 6 -> new Entregue("E", t);
            case 7 -> new DevolucaoSolicitada("E", t);
            default -> new Devolvido("E", t);
        };
    }
}
