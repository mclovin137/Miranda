package miranda.envios.outbox.dominio;

import miranda.contratos.EventoPublicado;

public record Pendente(long sequencia, EventoPublicado evento) {}
