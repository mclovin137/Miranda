package miranda.leitura.envio.dto;

import java.time.Instant;
import java.util.List;
import miranda.contratos.Envio;
import tools.jackson.databind.JsonNode;

public record DetalheDTO(EnvioNoPainelDTO envio, List<Fato> linhaDoTempo) {

    public record Fato(long versao, String tipo, Instant ocorridoEm, boolean tardio, Envio.Status status, JsonNode dados) {}
}
