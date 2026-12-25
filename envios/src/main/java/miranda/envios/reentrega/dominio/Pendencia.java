package miranda.envios.reentrega.dominio;

import java.time.Instant;

/** Prazo que venceu e já foi passado ao atendimento. */
public record Pendencia(String envioId, String etapa, Instant prazo, Instant escaladaEm) {}
