package miranda.fluxo;

import java.time.Duration;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.LongStream;
import miranda.simulador.Simulador;

/**
 * Mede o pico de fim de tarde com o sistema real em processos. Uso: scripts/carga.sh [eventos por minuto] [minutos].
 * O atraso vai da gravação do evento bruto até a linha no painel, com o mesmo relógio (o do PostgreSQL).
 */
public final class Carga {
    private Carga() {}

    public static void main(String[] args) throws Exception {
        int porMinuto = args.length > 0 ? Integer.parseInt(args[0]) : 3000;
        int minutos = args.length > 1 ? Integer.parseInt(args[1]) : 5;
        int total = porMinuto * minutos;
        List<Simulador.Chamada> lote = new Simulador(new Simulador.Config(17, total / 5, 0.10, 0.10, 0.10)).gerar();
        if (lote.size() < total) {
            throw new IllegalStateException("lote com " + lote.size() + " chamadas, menor que " + total);
        }
        List<Simulador.Chamada> chamadas = lote.subList(0, total);
        long[] respostas = new long[total];
        AtomicInteger erros = new AtomicInteger();
        try (Ambiente sistema = new Ambiente(Map.of(), "envios", "leitura", "reacao")) {
            sistema.cadastrar(chamadas);
            esperarPainel(sistema);
            long marco = sistema.db("envios").sql("select coalesce(max(id), 0) from evento_bruto").query(Long.class).single();
            long inicio = System.nanoTime();
            try (ExecutorService pool = Executors.newVirtualThreadPerTaskExecutor()) {
                for (int i = 0; i < total; i++) {
                    int n = i;
                    long quando = inicio + (long) (i * 60e9 / porMinuto);
                    TimeUnit.NANOSECONDS.sleep(Math.max(0, quando - System.nanoTime()));
                    pool.submit(() -> {
                        long t = System.nanoTime();
                        if (sistema.webhook(chamadas.get(n)) != 202) {
                            erros.incrementAndGet();
                        }
                        respostas[n] = System.nanoTime() - t;
                        return null;
                    });
                }
            }
            double segundos = (System.nanoTime() - inicio) / 1e9;
            esperarPainel(sistema);
            Map<String, Double> chegou = tempos(sistema, "envios", """
                    select e.envio_id || '/' || e.versao as chave, extract(epoch from b.recebido_em) as t
                    from envio_evento e join evento_bruto b on b.id = e.evento_bruto_id where b.id > %d""".formatted(marco));
            Map<String, Double> projetado = tempos(sistema, "leitura",
                    "select envio_id || '/' || versao as chave, extract(epoch from projetado_em) as t from linha_do_tempo");
            List<Double> atrasos = new java.util.ArrayList<>(chegou.entrySet().stream()
                    .map(e -> projetado.get(e.getKey()) - e.getValue()).toList());
            Collections.sort(atrasos);
            long[] r = LongStream.of(respostas).sorted().toArray();
            System.out.printf(java.util.Locale.ROOT, "RESULTADO chamadas=%d ritmo=%.0f/min erros=%d%n", total, total / segundos * 60, erros.get());
            System.out.printf(java.util.Locale.ROOT, "RESULTADO resposta_ms p50=%.1f p95=%.1f p99=%.1f max=%.1f%n",
                    r[total / 2] / 1e6, r[total * 95 / 100] / 1e6, r[total * 99 / 100] / 1e6, r[total - 1] / 1e6);
            int n = atrasos.size();
            System.out.printf(java.util.Locale.ROOT, "RESULTADO ate_o_painel_ms fatos=%d p50=%.0f p95=%.0f p99=%.0f max=%.0f%n", n,
                    atrasos.get(n / 2) * 1000, atrasos.get(n * 95 / 100) * 1000, atrasos.get(n * 99 / 100) * 1000, atrasos.get(n - 1) * 1000);
        }
    }

    private static void esperarPainel(Ambiente sistema) {
        org.awaitility.Awaitility.await().atMost(Duration.ofMinutes(10)).until(() ->
                sistema.contar("envios", "evento_bruto where situacao = 'PENDENTE'") == 0
                        && sistema.contar("envios", "envio_evento") == sistema.contar("leitura", "linha_do_tempo"));
    }

    private static Map<String, Double> tempos(Ambiente sistema, String app, String sql) {
        Map<String, Double> t = new java.util.HashMap<>();
        sistema.db(app).sql(sql).query(rs -> { t.put(rs.getString("chave"), rs.getDouble("t")); });
        return t;
    }
}
