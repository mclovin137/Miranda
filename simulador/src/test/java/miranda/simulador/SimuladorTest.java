package miranda.simulador;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class SimuladorTest {
    private static final Simulador.Config CONFIG = new Simulador.Config(42, 500, 0.10, 0.10, 0.10);
    private final List<Simulador.Chamada> chamadas = new Simulador(CONFIG).gerar();

    @Test
    void mesmaSementeMesmaSaida() {
        assertThat(new Simulador(CONFIG).gerar()).isEqualTo(chamadas);
        assertThat(new Simulador(new Simulador.Config(43, 500, 0.10, 0.10, 0.10)).gerar()).isNotEqualTo(chamadas);
    }

    @Test
    void repetidoEhCopiaExata() {
        Set<String> distintas = new HashSet<>();
        chamadas.forEach(c -> distintas.add(c.transportadora() + c.corpo()));
        long repetidas = chamadas.stream().filter(Simulador.Chamada::repetido).count();
        assertThat(repetidas).isPositive();
        assertThat(distintas).hasSize(chamadas.size() - (int) repetidas);
    }

    @Test
    void haAtrasadosEForaDeOrdem() {
        assertThat(chamadas).anyMatch(Simulador.Chamada::atrasado);
        Map<String, Simulador.Chamada> anterior = new HashMap<>();
        boolean trocada = false;
        for (Simulador.Chamada c : chamadas) {
            if (c.repetido() || c.atrasado()) {
                continue;
            }
            Simulador.Chamada antes = anterior.put(c.envioId(), c);
            trocada |= antes != null && c.ocorridoEm().isBefore(antes.ocorridoEm());
        }
        assertThat(trocada).isTrue();
    }

    @Test
    void linhaDeComandoEscreveUmaChamadaPorLinha() {
        java.io.PrintStream original = System.out;
        java.io.ByteArrayOutputStream saida = new java.io.ByteArrayOutputStream();
        try {
            System.setOut(new java.io.PrintStream(saida, true, java.nio.charset.StandardCharsets.UTF_8));
            Simulador.main(new String[] {"42", "3"});
        } finally {
            System.setOut(original);
        }
        assertThat(saida.toString(java.nio.charset.StandardCharsets.UTF_8).lines()).hasSizeGreaterThan(6)
                .allMatch(l -> l.matches("(veloz|rotasul)\\t\\{.*}"));
    }
}
