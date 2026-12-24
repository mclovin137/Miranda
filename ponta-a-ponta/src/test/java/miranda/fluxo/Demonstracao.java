package miranda.fluxo;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import miranda.simulador.Simulador;

/** Sistema completo no computador, sem Docker, com o simulador em ritmo baixo. Uso: scripts/demo.sh */
public final class Demonstracao {
    private Demonstracao() {}

    public static void main(String[] args) throws Exception {
        int envios = args.length > 0 ? Integer.parseInt(args[0]) : 120;
        long pausaMs = args.length > 1 ? Long.parseLong(args[1]) : 500;
        try (Ambiente sistema = new Ambiente(Map.of(), "envios", "leitura", "reacao")) {
            List<Simulador.Chamada> lote = new ArrayList<>(new Simulador(new Simulador.Config(2026, envios, 0.10, 0.15, 0.15)).gerar());
            sistema.cadastrar(lote);
            // Metade de uma vez, para o painel já abrir com envios em várias situações; o resto aos poucos.
            for (int i = 0; i < lote.size(); i++) {
                sistema.webhook(lote.get(i));
                if (i == lote.size() / 2) {
                    System.out.println("PRONTO " + Instant.now() + ": rode npm start na pasta painel e abra http://localhost:4200");
                }
                if (i > lote.size() / 2) {
                    Thread.sleep(pausaMs);
                }
            }
            System.out.println("Simulador terminou. Ctrl+C encerra.");
            Thread.sleep(Duration.ofDays(1));
        }
    }
}
