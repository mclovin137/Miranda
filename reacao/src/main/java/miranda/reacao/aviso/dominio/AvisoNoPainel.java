package miranda.reacao.aviso.dominio;

import java.time.Instant;

public record AvisoNoPainel(String tipo, String situacao, Instant atualizadoEm) {}
