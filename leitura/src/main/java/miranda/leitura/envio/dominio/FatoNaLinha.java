package miranda.leitura.envio.dominio;

import java.time.Instant;
import miranda.contratos.Envio;

/** {@code dados} é o JSON do evento publicado. */
public record FatoNaLinha(long versao, String tipo, Instant ocorridoEm, boolean tardio, Envio.Status status, String dados) {}
