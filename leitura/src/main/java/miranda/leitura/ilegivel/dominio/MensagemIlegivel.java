package miranda.leitura.ilegivel.dominio;

public record MensagemIlegivel(String topico, int particao, long posicao, String chave, String cabecalhos, String corpo, String erro) {}
