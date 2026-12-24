package miranda.simulador;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.random.RandomGenerator;
import java.util.random.RandomGeneratorFactory;

/**
 * Gera lotes de webhooks de duas transportadoras fictícias. A mesma semente produz a mesma saída, com
 * repetições, atrasos e troca de ordem. O corpo segue o formato da transportadora, não o evento padrão.
 */
public final class Simulador {
    /** Uma chamada de webhook. {@code repetido}: cópia exata de outra. {@code atrasado}: chega depois do fim do envio. */
    public record Chamada(String transportadora, String envioId, String cidade, Instant ocorridoEm, String corpo,
                          boolean repetido, boolean atrasado) {
        /** Corpo para POST /envios, que precisa vir antes dos webhooks do envio. */
        public String cadastro() {
            return "{\"id\":\"%s\",\"transportadora\":\"%s\",\"cidadeDestino\":\"%s\"}".formatted(envioId, transportadora, cidade);
        }
    }

    public record Config(long semente, int envios, double taxaRepetidos, double taxaAtrasados, double taxaTrocados,
                         Instant inicio, String prefixo) {
        public Config(long semente, int envios, double taxaRepetidos, double taxaAtrasados, double taxaTrocados) {
            this(semente, envios, taxaRepetidos, taxaAtrasados, taxaTrocados, INICIO, "ENV");
        }
    }

    private enum Passo { COLETADO, EM_TRANSITO, NO_CENTRO, SAIU, AUSENTE, AVARIA, ENTREGUE, DEVOLVIDO }

    private static final Instant INICIO = Instant.parse("2026-01-05T11:00:00Z");
    private static final List<String> CIDADES = List.of("Goiania", "Anapolis", "Uberlandia", "Campinas", "Joinville");

    private final Config config;
    private final RandomGenerator sorteio;

    public Simulador(Config config) {
        this.config = config;
        // Algoritmo fixado por nome: o padrão da JVM pode mudar e quebrar a reprodução pela semente.
        this.sorteio = RandomGeneratorFactory.of("L64X128MixRandom").create(config.semente());
    }

    public List<Chamada> gerar() {
        List<List<Chamada>> porEnvio = new ArrayList<>();
        for (int i = 1; i <= config.envios(); i++) {
            porEnvio.add(perturbar(historia(String.format(Locale.ROOT, "%s-%05d", config.prefixo(), i))));
        }
        return intercalar(porEnvio);
    }

    private List<Chamada> historia(String envioId) {
        String transportadora = sorteio.nextBoolean() ? "veloz" : "rotasul";
        String cidade = CIDADES.get(sorteio.nextInt(CIDADES.size()));
        List<Passo> passos = new ArrayList<>(List.of(Passo.COLETADO, Passo.EM_TRANSITO));
        if (sorteio.nextDouble() < 0.05) {
            passos.add(Passo.AVARIA);
        }
        if (sorteio.nextDouble() < 0.85) { // em 15% dos envios a transportadora pula a etapa do centro
            passos.add(Passo.NO_CENTRO);
        }
        int falhas = sorteio.nextDouble() < 0.7 ? 0 : 1 + sorteio.nextInt(3);
        for (int f = 0; f < falhas; f++) {
            passos.add(Passo.SAIU);
            passos.add(Passo.AUSENTE);
        }
        if (falhas == 3) {
            passos.add(Passo.DEVOLVIDO);
        } else {
            passos.add(Passo.SAIU);
            passos.add(Passo.ENTREGUE);
        }
        Instant quando = config.inicio().plus(Duration.ofMinutes(sorteio.nextInt(24 * 60)));
        List<Chamada> chamadas = new ArrayList<>();
        for (int n = 0; n < passos.size(); n++) {
            quando = quando.plus(Duration.ofMinutes(20 + sorteio.nextInt(10 * 60)));
            String corpo = transportadora.equals("veloz")
                    ? corpoVeloz(envioId, n, passos.get(n), quando, cidade)
                    : corpoRotaSul(envioId, passos.get(n), quando, cidade);
            chamadas.add(new Chamada(transportadora, envioId, cidade, quando, corpo, false, false));
        }
        return chamadas;
    }

    private List<Chamada> perturbar(List<Chamada> historia) {
        List<Chamada> saida = new ArrayList<>(historia);
        for (int i = 0; i + 1 < saida.size(); i++) {
            if (sorteio.nextDouble() < config.taxaTrocados()) {
                saida.add(i, saida.remove(i + 1));
            }
        }
        if (saida.size() > 2 && sorteio.nextDouble() < config.taxaAtrasados()) {
            Chamada c = saida.remove(1 + sorteio.nextInt(saida.size() - 2));
            saida.add(new Chamada(c.transportadora(), c.envioId(), c.cidade(), c.ocorridoEm(), c.corpo(), false, true));
        }
        for (Chamada c : List.copyOf(saida)) {
            if (sorteio.nextDouble() < config.taxaRepetidos()) {
                int depois = saida.indexOf(c) + 1;
                saida.add(depois + sorteio.nextInt(saida.size() - depois + 1),
                        new Chamada(c.transportadora(), c.envioId(), c.cidade(), c.ocorridoEm(), c.corpo(), true, c.atrasado()));
            }
        }
        return saida;
    }

    private List<Chamada> intercalar(List<List<Chamada>> porEnvio) {
        List<Chamada> saida = new ArrayList<>();
        int[] posicao = new int[porEnvio.size()];
        List<Integer> abertos = new ArrayList<>();
        for (int i = 0; i < posicao.length; i++) {
            abertos.add(i);
        }
        while (!abertos.isEmpty()) {
            int sorteado = sorteio.nextInt(abertos.size());
            int envio = abertos.get(sorteado);
            saida.add(porEnvio.get(envio).get(posicao[envio]++));
            if (posicao[envio] == porEnvio.get(envio).size()) {
                abertos.set(sorteado, abertos.getLast());
                abertos.removeLast();
            }
        }
        return saida;
    }

    /** Veloz: envia id próprio e horário em UTC. */
    private static String corpoVeloz(String envioId, int n, Passo passo, Instant quando, String cidade) {
        String codigo = switch (passo) {
            case COLETADO -> "PICKED_UP";
            case EM_TRANSITO -> "IN_TRANSIT";
            case NO_CENTRO -> "AT_HUB";
            case SAIU -> "OUT_FOR_DELIVERY";
            case AUSENTE -> "FAILED_ABSENT";
            case AVARIA -> "DAMAGED";
            case ENTREGUE -> "DELIVERED";
            case DEVOLVIDO -> "RETURNED";
        };
        return "{\"id\":\"%s-%d\",\"shipment\":\"%s\",\"status\":\"%s\",\"at\":\"%s\",\"city\":\"%s\"}"
                .formatted(envioId, n, envioId, codigo, quando, cidade);
    }

    /** Rota Sul: não envia id, usa códigos numéricos e horário de Brasília. */
    private static String corpoRotaSul(String envioId, Passo passo, Instant quando, String cidade) {
        int codigo = switch (passo) {
            case COLETADO -> 10;
            case EM_TRANSITO -> 20;
            case NO_CENTRO -> 30;
            case SAIU -> 40;
            case AUSENTE -> 51;
            case AVARIA -> 53;
            case ENTREGUE -> 60;
            case DEVOLVIDO -> 70;
        };
        return "{\"pedido\":\"%s\",\"ocorrencia\":%d,\"data\":\"%s\",\"cidade\":\"%s\"}"
                .formatted(envioId, codigo, quando.atOffset(ZoneOffset.ofHours(-3)), cidade);
    }

    /** Uso: Simulador [semente] [envios]. Escreve uma chamada por linha: transportadora, TAB, corpo. */
    public static void main(String[] args) {
        long semente = args.length > 0 ? Long.parseLong(args[0]) : 42;
        int envios = args.length > 1 ? Integer.parseInt(args[1]) : 100;
        StringBuilder saida = new StringBuilder();
        for (Chamada c : new Simulador(new Config(semente, envios, 0.10, 0.10, 0.10)).gerar()) {
            saida.append(c.transportadora()).append('\t').append(c.corpo()).append('\n');
        }
        System.out.print(saida);
    }
}
