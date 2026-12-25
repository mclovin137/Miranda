package miranda.reacao.prazo.dto;

import java.time.Instant;

public record AlertaDTO(String status, Instant desde, Instant criadoEm) {}
