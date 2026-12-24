package miranda.contratos;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import miranda.contratos.Envio.Status;

/**
 * Um fato já gravado, no formato CloudEvents 1.0 em modo binário: atributos nos cabeçalhos {@code ce_*},
 * dados no corpo. Leva o estado resultante para que as projeções não repitam a regra.
 */
public record EventoPublicado(UUID id, String origem, String tipo, String envioId, Instant ocorridoEm, long versao,
                              boolean tardio, Status status, int tentativas, String traceparent, String dados) {
    public static final String TOPICO = "miranda.envios";
    public static final String ESQUEMA = "urn:miranda:evento-envio:v" + Eventos.VERSAO_DO_ESQUEMA;

    public EventoEnvio evento() {
        return Eventos.ler(tipo, ocorridoEm, dados);
    }

    public Map<String, String> cabecalhos() {
        Map<String, String> c = new LinkedHashMap<>();
        c.put("content-type", "application/json");
        c.put("ce_specversion", "1.0");
        c.put("ce_id", id.toString());
        c.put("ce_source", origem);
        c.put("ce_type", tipo);
        c.put("ce_subject", envioId);
        c.put("ce_time", ocorridoEm.toString());
        c.put("ce_dataschema", ESQUEMA);
        c.put("ce_versaoenvio", Long.toString(versao));
        c.put("ce_tardio", Boolean.toString(tardio));
        c.put("ce_statusenvio", status.name());
        c.put("ce_tentativas", Integer.toString(tentativas));
        if (traceparent != null) {
            c.put("ce_traceparent", traceparent);
            c.put("traceparent", traceparent);
        }
        return c;
    }

    /** @throws IllegalArgumentException se faltar atributo obrigatório ou algum valor for inválido */
    public static EventoPublicado de(Map<String, String> c, String dados) {
        return new EventoPublicado(UUID.fromString(exigir(c, "ce_id")), exigir(c, "ce_source"), exigir(c, "ce_type"),
                exigir(c, "ce_subject"), instante(exigir(c, "ce_time")), Long.parseLong(exigir(c, "ce_versaoenvio")),
                Boolean.parseBoolean(exigir(c, "ce_tardio")), Status.valueOf(exigir(c, "ce_statusenvio")),
                Integer.parseInt(exigir(c, "ce_tentativas")), opcional(c.get("ce_traceparent")), dados);
    }

    private static Instant instante(String valor) {
        try {
            return Instant.parse(valor);
        } catch (java.time.DateTimeException e) {
            throw new IllegalArgumentException("ce_time inválido: " + valor, e);
        }
    }

    /** O Debezium envia o cabeçalho vazio quando a coluna é nula. */
    private static String opcional(String valor) {
        return valor == null || valor.isBlank() ? null : valor;
    }

    private static String exigir(Map<String, String> c, String nome) {
        String valor = c.get(nome);
        if (valor == null || valor.isBlank()) {
            throw new IllegalArgumentException("cabeçalho ausente: " + nome);
        }
        return valor;
    }
}
