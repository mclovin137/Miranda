package miranda.reacao.prazo.dominio;

import java.time.Duration;
import java.time.Instant;
import miranda.contratos.Envio.Status;
import miranda.contratos.EventoPublicado;

/**
 * A última etapa conhecida de um envio. O resultado é o mesmo com fatos repetidos ou fora de ordem.
 *
 * @param desde último fato da transportadora que mudou o estado
 * @param alertado valor de {@code desde} já avisado
 */
public record UltimaEtapa(Status status, long versao, Instant desde, Instant alertado, Instant finalizadoEm) {

    public static UltimaEtapa inicial() {
        return new UltimaEtapa(Status.CRIADO, 0, null, null, null);
    }

    public UltimaEtapa com(EventoPublicado e, Instant agora) {
        boolean moveRelogio = !e.tardio() && e.origem().startsWith("/transportadoras/");
        Instant novoDesde = moveRelogio && (desde == null || e.ocorridoEm().isAfter(desde)) ? e.ocorridoEm() : desde;
        Status novoStatus = e.versao() > versao ? e.status() : status;
        Instant fim = finalizadoEm == null && novoStatus.finalizado() ? agora : finalizadoEm;
        return new UltimaEtapa(novoStatus, Math.max(versao, e.versao()), novoDesde, alertado, fim);
    }

    public UltimaEtapa avisada() {
        return new UltimaEtapa(status, versao, desde, desde, null);
    }

    public boolean passouDe(Duration limite, Instant agora) {
        return limite != null && desde != null && !desde.equals(alertado) && desde.plus(limite).isBefore(agora);
    }
}
