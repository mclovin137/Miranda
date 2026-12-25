package miranda.envios.historico.dominio;

import miranda.contratos.EventoPublicado;

/** {@code posicao} é a ordem de gravação entre todos os envios. */
public record FatoGravado(long posicao, EventoPublicado evento) {}
