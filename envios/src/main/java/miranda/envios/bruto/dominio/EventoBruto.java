package miranda.envios.bruto.dominio;

import java.time.Instant;

/** O corpo exato que a transportadora mandou, ainda sem tradução. */
public record EventoBruto(long id, String transportadora, byte[] corpo, Instant recebidoEm, String traceparent) {}
