package miranda.leitura.envio.dominio;

import miranda.contratos.Envio;

/** Número e cidade aceitam o começo do texto; {@code apos} é o último id da página anterior. */
public record Busca(String numero, String cidade, Envio.Status status, String apos) {}
