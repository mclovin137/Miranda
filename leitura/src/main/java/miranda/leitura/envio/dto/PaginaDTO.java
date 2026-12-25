package miranda.leitura.envio.dto;

import java.util.List;

/** {@code proxima} é o valor de {@code apos} da página seguinte, ou nulo na última. */
public record PaginaDTO(List<EnvioNoPainelDTO> envios, String proxima) {}
