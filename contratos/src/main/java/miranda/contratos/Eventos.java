package miranda.contratos;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import miranda.contratos.EventoEnvio.*;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Nome e conteúdo de cada tipo de evento, iguais no banco e no Kafka. */
public final class Eventos {
    public static final String PREFIXO = "miranda.envio.";
    public static final int VERSAO_DO_ESQUEMA = 1;
    private static final JsonMapper JSON = JsonMapper.builder().build();

    private Eventos() {}

    public static String tipo(EventoEnvio evento) {
        return PREFIXO + evento.getClass().getSimpleName();
    }

    public static String dados(EventoEnvio evento) {
        Map<String, Object> dados = new LinkedHashMap<>();
        dados.put("envioId", evento.envioId());
        switch (evento) {
            case Registrado r -> {
                dados.put("transportadora", r.transportadora());
                dados.put("cidadeDestino", r.cidadeDestino());
            }
            case EmTransito t -> local(dados, t.local());
            case ChegouAoCentro c -> local(dados, c.local());
            case Ocorrencia o -> dados.put("motivo", o.motivo().name());
            case Coletado c -> { }
            case SaiuParaEntrega s -> { }
            case Entregue e -> { }
            case DevolucaoSolicitada d -> { }
            case Devolvido d -> { }
        }
        return JSON.writeValueAsString(dados);
    }

    public static EventoEnvio ler(String tipo, Instant ocorridoEm, String dadosJson) {
        JsonNode dados = JSON.readTree(dadosJson);
        String id = dados.required("envioId").asString();
        return switch (tipo.substring(PREFIXO.length())) {
            case "Registrado" -> new Registrado(id, ocorridoEm, dados.required("transportadora").asString(),
                    dados.required("cidadeDestino").asString());
            case "Coletado" -> new Coletado(id, ocorridoEm);
            case "EmTransito" -> new EmTransito(id, ocorridoEm, dados.path("local").asString(null));
            case "ChegouAoCentro" -> new ChegouAoCentro(id, ocorridoEm, dados.path("local").asString(null));
            case "SaiuParaEntrega" -> new SaiuParaEntrega(id, ocorridoEm);
            case "Ocorrencia" -> new Ocorrencia(id, ocorridoEm, Motivo.valueOf(dados.required("motivo").asString()));
            case "Entregue" -> new Entregue(id, ocorridoEm);
            case "DevolucaoSolicitada" -> new DevolucaoSolicitada(id, ocorridoEm);
            case "Devolvido" -> new Devolvido(id, ocorridoEm);
            default -> throw new IllegalArgumentException("tipo de evento desconhecido: " + tipo);
        };
    }

    private static void local(Map<String, Object> dados, String local) {
        if (local != null) {
            dados.put("local", local);
        }
    }
}
