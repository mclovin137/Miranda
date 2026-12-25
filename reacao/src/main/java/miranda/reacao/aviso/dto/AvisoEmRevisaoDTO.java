package miranda.reacao.aviso.dto;

public record AvisoEmRevisaoDTO(long id, String envioId, String tipo, int tentativas, String motivo) {}
