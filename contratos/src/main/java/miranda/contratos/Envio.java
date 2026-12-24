package miranda.contratos;

import java.time.Instant;
import java.util.List;

/**
 * Estado de um envio, derivado só do histórico. Nenhum fato é recusado: {@link #aplicar} diz se ele
 * mudou o estado ou se entrou como tardio (ver docs/adr/001-fato-e-estado.md).
 */
public record Envio(String id, Status status, Instant ultimoFatoEm, int tentativas,
                    boolean devolucaoSolicitada, long versao) {

    public static final int LIMITE_DE_TENTATIVAS = 3;

    public enum Status {
        CRIADO, COLETADO, EM_TRANSITO, NO_CENTRO, SAIU_PARA_ENTREGA, COM_OCORRENCIA, ENTREGUE, DEVOLVIDO;

        public boolean finalizado() {
            return this == ENTREGUE || this == DEVOLVIDO;
        }
    }

    public record Resultado(Envio envio, boolean tardio) {}

    public static Envio novo(String id) {
        return new Envio(id, Status.CRIADO, Instant.MIN, 0, false, 0);
    }

    public static Envio reconstruir(String id, List<? extends EventoEnvio> historico) {
        Envio envio = novo(id);
        for (EventoEnvio evento : historico) {
            envio = envio.aplicar(evento).envio();
        }
        return envio;
    }

    public Resultado aplicar(EventoEnvio evento) {
        if (!evento.envioId().equals(id)) {
            throw new IllegalArgumentException("evento do envio " + evento.envioId() + " aplicado em " + id);
        }
        if (status.finalizado()) {
            return new Resultado(new Envio(id, status, ultimoFatoEm, tentativas, devolucaoSolicitada, versao + 1), true);
        }
        int novasTentativas = evento instanceof EventoEnvio.Ocorrencia o && o.motivo().contaTentativa()
                ? tentativas + 1 : tentativas;
        if (evento instanceof EventoEnvio.Registrado) {
            return new Resultado(new Envio(id, status, ultimoFatoEm, tentativas, devolucaoSolicitada, versao + 1), false);
        }
        if (evento instanceof EventoEnvio.DevolucaoSolicitada) {
            return new Resultado(new Envio(id, status, ultimoFatoEm, novasTentativas, true, versao + 1), false);
        }
        Status destino = destino(evento);
        // Fato mais antigo que o último aplicado não volta o estado; o fim vale mesmo com relógio atrasado.
        if (evento.ocorridoEm().isBefore(ultimoFatoEm) && !destino.finalizado()) {
            return new Resultado(new Envio(id, status, ultimoFatoEm, novasTentativas, devolucaoSolicitada, versao + 1), true);
        }
        Instant instante = evento.ocorridoEm().isBefore(ultimoFatoEm) ? ultimoFatoEm : evento.ocorridoEm();
        return new Resultado(new Envio(id, destino, instante, novasTentativas, devolucaoSolicitada, versao + 1), false);
    }

    public boolean devePedirDevolucao() {
        return !status.finalizado() && !devolucaoSolicitada && tentativas >= LIMITE_DE_TENTATIVAS;
    }

    private Status destino(EventoEnvio evento) {
        return switch (evento) {
            case EventoEnvio.Registrado r -> status;
            case EventoEnvio.Coletado c -> Status.COLETADO;
            case EventoEnvio.EmTransito t -> Status.EM_TRANSITO;
            case EventoEnvio.ChegouAoCentro c -> Status.NO_CENTRO;
            case EventoEnvio.SaiuParaEntrega s -> Status.SAIU_PARA_ENTREGA;
            case EventoEnvio.Ocorrencia o -> Status.COM_OCORRENCIA;
            case EventoEnvio.Entregue e -> Status.ENTREGUE;
            case EventoEnvio.DevolucaoSolicitada d -> status;
            case EventoEnvio.Devolvido d -> Status.DEVOLVIDO;
        };
    }
}
