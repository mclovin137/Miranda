package miranda.reacao.prazo.dominio;

import java.time.Instant;

public record AlertaGuardado(String status, Instant desde, Instant criadoEm) {}
