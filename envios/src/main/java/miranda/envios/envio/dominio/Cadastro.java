package miranda.envios.envio.dominio;

/** Nada disso muda depois de criado. Repetir o mesmo cadastro é aceito; outro com o mesmo id, não. */
public record Cadastro(String id, String transportadora, String cidadeDestino) {}
