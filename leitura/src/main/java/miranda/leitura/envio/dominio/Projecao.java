package miranda.leitura.envio.dominio;

import java.time.Instant;
import miranda.contratos.EventoPublicado;

/** O que um fato muda no painel. Campo nulo não muda nada. */
public record Projecao(EventoPublicado evento, String transportadora, String cidadeDestino, Instant ultimoEventoEm) {}
