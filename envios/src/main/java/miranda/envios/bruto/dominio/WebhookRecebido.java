package miranda.envios.bruto.dominio;

import java.time.Instant;

public record WebhookRecebido(String transportadora, byte[] corpo, String assinatura, Instant assinadoEm, String traceparent) {}
