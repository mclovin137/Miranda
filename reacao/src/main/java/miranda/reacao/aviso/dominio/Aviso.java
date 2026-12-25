package miranda.reacao.aviso.dominio;

/** Um aviso reservado para envio. {@code tentativas} já conta a atual. */
public record Aviso(long id, String envioId, String tipo, int tentativas) {}
