package miranda.contratos;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class IdEAssinaturaTest {
    private static final Instant T0 = Instant.parse("2026-01-05T12:00:00Z");
    private static final byte[] SEGREDO = "segredo-de-teste".getBytes(StandardCharsets.UTF_8);
    private static final byte[] CORPO = "{}".getBytes(StandardCharsets.UTF_8);

    @Test
    void mesmoFatoMesmoId() {
        assertThat(EventoId.doConteudo("a", "E", "10", T0, null)).isEqualTo(EventoId.doConteudo("a", "E", "10", T0, null));
        assertThat(EventoId.doConteudo("a", "E", "10", T0, null)).isNotEqualTo(EventoId.doConteudo("a", "E", "20", T0, null));
    }

    @Test
    void idsNaoColidemEntreTransportadorasNemEntreCampos() {
        assertThat(EventoId.daOrigem("a", "1")).isNotEqualTo(EventoId.daOrigem("b", "1"));
        assertThat(EventoId.daOrigem("ab", "c")).isNotEqualTo(EventoId.daOrigem("a", "bc"));
        assertThat(EventoId.daOrigem("a", "1").version()).isEqualTo(8);
        assertThat(EventoId.daOrigem("a", "1").variant()).isEqualTo(2);
    }

    @Test
    void assinaturaProtegeCorpoInstanteEJanela() {
        long t = T0.getEpochSecond();
        String hex = Assinatura.assinar(SEGREDO, t, CORPO);
        assertThat(Assinatura.confere(SEGREDO, t, CORPO, hex, T0)).isTrue();
        assertThat(Assinatura.confere(SEGREDO, t, "{ }".getBytes(StandardCharsets.UTF_8), hex, T0)).isFalse();
        assertThat(Assinatura.confere(SEGREDO, t + 1, CORPO, hex, T0)).isFalse();
        assertThat(Assinatura.confere(SEGREDO, t, CORPO, hex, T0.plusSeconds(301))).isFalse();
        assertThat(Assinatura.confere(SEGREDO, t, CORPO, hex, T0.minusSeconds(301))).isFalse();
        assertThat(Assinatura.confere(SEGREDO, t, CORPO, "zz", T0)).isFalse();
        String extremo = Assinatura.assinar(SEGREDO, Long.MIN_VALUE, CORPO);
        assertThat(Assinatura.confere(SEGREDO, Long.MIN_VALUE, CORPO, extremo, T0)).isFalse();
    }
}
