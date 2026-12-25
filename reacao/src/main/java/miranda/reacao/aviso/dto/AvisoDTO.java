package miranda.reacao.aviso.dto;

import java.time.Instant;

/** Público: diz que houve aviso, sem destinatário nem texto. */
public record AvisoDTO(String tipo, String situacao, Instant atualizadoEm) {}
