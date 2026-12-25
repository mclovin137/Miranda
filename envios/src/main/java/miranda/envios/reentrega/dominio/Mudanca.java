package miranda.envios.reentrega.dominio;

import java.time.Duration;

/** O que fazer com a saga do envio. Sem {@code criar}, só atualiza a que existe: a maioria dos envios nunca tem ocorrência. */
public record Mudanca(Etapa etapa, Duration prazo, boolean criar) {}
