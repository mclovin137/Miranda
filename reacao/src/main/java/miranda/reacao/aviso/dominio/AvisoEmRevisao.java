package miranda.reacao.aviso.dominio;

public record AvisoEmRevisao(long id, String envioId, String tipo, int tentativas, String motivo) {}
