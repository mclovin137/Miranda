package miranda.leitura.envio.dto;

import java.time.Instant;
import miranda.contratos.Envio;

public record EnvioNoPainelDTO(String envioId, String transportadora, String cidadeDestino, Envio.Status status, int tentativas, Instant ultimoEventoEm) {}
