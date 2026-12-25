package miranda.leitura.envio.dominio;

import java.time.Instant;
import miranda.contratos.Envio;

public record EnvioNoPainel(String envioId, String transportadora, String cidadeDestino, Envio.Status status, int tentativas, Instant ultimoEventoEm) {}
