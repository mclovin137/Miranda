package miranda.envios.reentrega.dto;

import java.time.Instant;

public record PendenciaDTO(String envioId, String etapa, Instant prazo, Instant escaladaEm) {}
