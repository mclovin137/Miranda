package miranda.reacao.prazo.dominio;

import java.time.Instant;
import miranda.contratos.Envio.Status;

/** O envio está na mesma etapa desde {@code desde}, além do limite dela. */
public record Alerta(String envioId, Status status, Instant desde) {}
