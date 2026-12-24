package miranda.verificacao;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import miranda.contratos.Assinatura;
import miranda.contratos.Envio;
import miranda.contratos.Envio.Status;
import miranda.contratos.EventoEnvio;
import miranda.contratos.EventoEnvio.*;
import miranda.contratos.EventoId;
import miranda.simulador.Simulador;

/** Provas da base sem dependências externas. Vira JUnit quando o build Maven dos módulos existir. */
public final class VerificarBase {
    private static int provas;
    private static final Instant T0 = Instant.parse("2026-01-05T12:00:00Z");

    public static void main(String[] args) {
        regrasDeEstado();
        propriedades();
        idDoEvento();
        assinatura();
        simulador();
        System.out.println(provas + " provas ok");
    }

    private static Instant h(int horas) { return T0.plusSeconds(horas * 3600L); }

    private static void regrasDeEstado() {
        igual("pula etapa", Status.ENTREGUE, de(new Coletado("E", h(0)), new Entregue("E", h(1))).status());
        igual("avaria em trânsito", Status.COM_OCORRENCIA,
                de(new EmTransito("E", h(0), "x"), new Ocorrencia("E", h(1), Motivo.AVARIA)).status());
        igual("avaria não conta tentativa", 0, de(new Ocorrencia("E", h(1), Motivo.AVARIA)).tentativas());
        igual("entrega logo após ocorrência", Status.ENTREGUE,
                de(new Ocorrencia("E", h(0), Motivo.DESTINATARIO_AUSENTE), new Entregue("E", h(1))).status());
        igual("volta ao centro", Status.NO_CENTRO,
                de(new SaiuParaEntrega("E", h(0)), new ChegouAoCentro("E", h(5), "x")).status());

        Envio saiu = de(new SaiuParaEntrega("E", h(5)));
        Envio.Resultado antigo = saiu.aplicar(new EmTransito("E", h(1), "x"));
        verdade("fato antigo é tardio e não volta o estado", antigo.tardio() && antigo.envio().status() == Status.SAIU_PARA_ENTREGA);
        igual("fato tardio entra no histórico", 2L, antigo.envio().versao());

        Envio entregue = de(new Entregue("E", h(5)));
        Envio.Resultado depois = entregue.aplicar(new SaiuParaEntrega("E", h(9)));
        verdade("nada muda após o fim", depois.tardio() && depois.envio().status() == Status.ENTREGUE);

        Envio tres = de(aus(1), aus(2), aus(3));
        verdade("terceira falha pede devolução", tres.devePedirDevolucao() && !de(aus(1), aus(2)).devePedirDevolucao());
        Envio pedida = tres.aplicar(new DevolucaoSolicitada("E", h(4))).envio();
        verdade("pedido de devolução não é devolução", pedida.status() == Status.COM_OCORRENCIA && !pedida.devePedirDevolucao());
        lanca("evento de outro envio", () -> Envio.novo("E").aplicar(new Coletado("F", h(0))));
    }

    private static void propriedades() {
        Random r = new Random(7);
        for (int i = 0; i < 20_000; i++) {
            List<EventoEnvio> historico = new ArrayList<>();
            Envio e = Envio.novo("E");
            int n = r.nextInt(12);
            for (int k = 0; k < n; k++) {
                EventoEnvio ev = sortear(r);
                Envio antes = e;
                e = e.aplicar(ev).envio();
                historico.add(ev);
                if (antes.status().finalizado() && e.status() != antes.status()) falha("estado final mudou");
                if (e.versao() != k + 1) falha("fato não contado");
                if (e.ultimoFatoEm().isBefore(antes.ultimoFatoEm())) falha("relógio voltou");
            }
            if (!Envio.reconstruir("E", historico).equals(e)) falha("reconstrução diverge");
        }
        provas += 4;
    }

    private static void idDoEvento() {
        igual("mesmo conteúdo, mesmo id", EventoId.doConteudo("a", "E", "10", T0, null), EventoId.doConteudo("a", "E", "10", T0, null));
        verdade("transportadoras não colidem", !EventoId.daOrigem("a", "1").equals(EventoId.daOrigem("b", "1")));
        verdade("fronteira entre campos", !EventoId.daOrigem("ab", "c").equals(EventoId.daOrigem("a", "bc")));
        verdade("UUID v8 válido", EventoId.daOrigem("a", "1").version() == 8 && EventoId.daOrigem("a", "1").variant() == 2);
    }

    private static void assinatura() {
        byte[] s = "segredo-de-teste".getBytes(StandardCharsets.UTF_8);
        byte[] corpo = "{}".getBytes(StandardCharsets.UTF_8);
        long t = T0.getEpochSecond();
        String hex = Assinatura.assinar(s, t, corpo);
        verdade("assinatura válida", Assinatura.confere(s, t, corpo, hex, T0));
        verdade("corpo alterado", !Assinatura.confere(s, t, "{ }".getBytes(StandardCharsets.UTF_8), hex, T0));
        verdade("instante alterado", !Assinatura.confere(s, t + 1, corpo, hex, T0));
        verdade("fora da janela", !Assinatura.confere(s, t, corpo, hex, T0.plusSeconds(301)));
        verdade("do futuro", !Assinatura.confere(s, t, corpo, hex, T0.minusSeconds(301)));
        verdade("instante extremo", !Assinatura.confere(s, Long.MIN_VALUE, corpo, Assinatura.assinar(s, Long.MIN_VALUE, corpo), T0));
        verdade("assinatura malformada", !Assinatura.confere(s, t, corpo, "zz", T0));
    }

    private static void simulador() {
        Simulador.Config c = new Simulador.Config(42, 500, 0.10, 0.10, 0.10);
        List<Simulador.Chamada> a = new Simulador(c).gerar();
        igual("mesma semente, mesma saída", a, new Simulador(c).gerar());
        verdade("outra semente, outra saída", !a.equals(new Simulador(new Simulador.Config(43, 500, 0.10, 0.10, 0.10)).gerar()));
        long repetidos = a.stream().filter(Simulador.Chamada::repetido).count();
        verdade("há repetidos e atrasados", repetidos > 0 && a.stream().anyMatch(Simulador.Chamada::atrasado));
        Set<String> distintos = new HashSet<>();
        a.forEach(x -> distintos.add(x.transportadora() + x.corpo()));
        igual("repetido é cópia exata", (long) a.size() - repetidos, (long) distintos.size());
        boolean trocado = false;
        for (int i = 0; i < a.size() && !trocado; i++) {
            for (int j = i + 1; j < a.size() && !trocado; j++) {
                var x = a.get(i); var y = a.get(j);
                trocado = x.envioId().equals(y.envioId()) && !y.repetido() && !y.atrasado() && y.ocorridoEm().isBefore(x.ocorridoEm());
            }
        }
        verdade("há eventos fora de ordem", trocado);
    }

    private static Ocorrencia aus(int horas) { return new Ocorrencia("E", h(horas), Motivo.DESTINATARIO_AUSENTE); }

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

    private static void igual(String nome, Object esperado, Object obtido) {
        if (!esperado.equals(obtido)) falha(nome + ": esperado " + esperado + ", obtido " + obtido);
        provas++;
    }

    private static void verdade(String nome, boolean ok) { igual(nome, true, ok); }

    private static void lanca(String nome, Runnable acao) {
        try { acao.run(); } catch (IllegalArgumentException e) { provas++; return; }
        falha(nome);
    }

    private static void falha(String m) { throw new AssertionError(m); }
}
