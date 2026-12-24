package miranda.contratos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.networknt.schema.InputFormat;
import com.networknt.schema.Schema;
import com.networknt.schema.SchemaRegistry;
import com.networknt.schema.SpecificationVersion;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import miranda.contratos.EventoEnvio.*;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/** O esquema vigente aceita o que o código produz e continua compatível com o que já foi publicado. */
class EsquemaTest {
    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final String ATUAL = ler("/esquemas/evento-envio.v1.json");
    private static final String PUBLICADO = ler("/esquemas/publicado/evento-envio.v1.json");
    private static final Schema ESQUEMA =
            SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12).getSchema(ATUAL);

    @Test
    void aceitaExemplosPublicadosDeTodosOsTipos() {
        Set<String> tipos = new HashSet<>();
        for (JsonNode exemplo : JSON.readTree(ler("/exemplos/v1/eventos.json"))) {
            assertThat(erros(exemplo)).as(exemplo.toString()).isEmpty();
            tipos.add(exemplo.get("type").asString());
        }
        assertThat(tipos).isEqualTo(ramos(JSON.readTree(ATUAL)).keySet());
    }

    @Test
    void recusaEventosInvalidos() {
        for (JsonNode caso : JSON.readTree(ler("/exemplos/invalidos/eventos.json"))) {
            assertThat(erros(caso.get("evento"))).as(caso.get("motivo").asString()).isNotEmpty();
        }
    }

    @Test
    void codigoEEsquemaConcordamEmTodosOsTipos() {
        Instant t = Instant.parse("2026-01-05T12:00:00.123Z");
        List<EventoEnvio> eventos = List.of(new Registrado("E", t, "veloz", "Goiania"), new Coletado("E", t),
                new EmTransito("E", t, "Anapolis"), new EmTransito("E", t, null), new ChegouAoCentro("E", t, "x"),
                new SaiuParaEntrega("E", t), new Ocorrencia("E", t, Motivo.AVARIA), new Entregue("E", t),
                new DevolucaoSolicitada("E", t), new Devolvido("E", t));
        assertThat(eventos.stream().map(Object::getClass).distinct().count())
                .isEqualTo(EventoEnvio.class.getPermittedSubclasses().length);
        for (EventoEnvio evento : eventos) {
            EventoPublicado p = new EventoPublicado(UUID.randomUUID(), "/transportadoras/veloz", Eventos.tipo(evento), "E", t,
                    3, false, Envio.Status.COLETADO, 1, "00-" + "a".repeat(32) + "-" + "b".repeat(16) + "-01", Eventos.dados(evento));
            assertThat(erros(estruturado(p))).as(p.toString()).isEmpty();
            assertThat(EventoPublicado.de(p.cabecalhos(), p.dados())).isEqualTo(p);
            assertThat(p.evento()).isEqualTo(evento);
        }
    }

    @Test
    void recusaCabecalhosIncompletosOuInvalidos() {
        EventoPublicado p = new EventoPublicado(UUID.randomUUID(), "/miranda/cadastro", "miranda.envio.Coletado", "E",
                Instant.EPOCH, 1, false, Envio.Status.COLETADO, 0, null, "{\"envioId\":\"E\"}");
        for (String nome : List.of("ce_id", "ce_time", "ce_versaoenvio", "ce_statusenvio")) {
            Map<String, String> c = new LinkedHashMap<>(p.cabecalhos());
            c.put(nome, "invalido");
            assertThatThrownBy(() -> EventoPublicado.de(c, p.dados())).as(nome).isInstanceOf(IllegalArgumentException.class);
            c.remove(nome);
            assertThatThrownBy(() -> EventoPublicado.de(c, p.dados())).as(nome).hasMessageContaining(nome);
        }
        assertThatThrownBy(() -> Eventos.ler("miranda.envio.Perdido", Instant.EPOCH, p.dados()))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void esquemaVigenteEhCompativelComOPublicado() {
        assertThat(quebras(JSON.readTree(PUBLICADO), JSON.readTree(ATUAL), "$")).isEmpty();
    }

    @Test
    void verificadorDeCompatibilidadeDetectaQuebras() {
        assertThat(quebrasApos(e -> props(e).putObject("novo").put("type", "string"))).isEmpty();
        assertThat(quebrasApos(e -> ((ArrayNode) e.get("required")).add("traceparent"))).isNotEmpty();
        assertThat(quebrasApos(e -> props(e).remove("tardio"))).isNotEmpty();
        assertThat(quebrasApos(e -> ((ArrayNode) e.get("allOf")).remove(0))).isNotEmpty();
        assertThat(quebrasApos(e -> e.put("additionalProperties", false))).isNotEmpty();
    }

    private static List<String> quebrasApos(java.util.function.Consumer<ObjectNode> mudanca) {
        ObjectNode novo = (ObjectNode) JSON.readTree(PUBLICADO);
        mudanca.accept(novo);
        return quebras(JSON.readTree(PUBLICADO), novo, "$");
    }

    private static ObjectNode props(ObjectNode esquema) { return (ObjectNode) esquema.get("properties"); }

    /** Compatível: propriedade opcional nova ou tipo de evento novo. Qualquer outra diferença exige esquema v2. */
    private static List<String> quebras(JsonNode antigo, JsonNode novo, String onde) {
        List<String> erros = new ArrayList<>();
        if (!antigo.isObject() || !novo.isObject()) {
            return antigo.equals(novo) ? erros : List.of("alterado: " + onde);
        }
        Set<String> chaves = new TreeSet<>(antigo.propertyNames());
        chaves.addAll(novo.propertyNames());
        for (String chave : chaves) {
            String local = onde + "." + chave;
            if (chave.equals("description") || chave.equals("title")) {
                continue;
            }
            if (local.equals("$.allOf")) {
                Map<String, JsonNode> depois = novo.has(chave) ? ramos(novo) : Map.of();
                ramos(antigo).forEach((tipo, ramo) -> {
                    if (depois.containsKey(tipo)) {
                        erros.addAll(quebras(ramo, depois.get(tipo), tipo));
                    } else {
                        erros.add("tipo removido: " + tipo);
                    }
                });
            } else if (!novo.has(chave)) {
                erros.add("removido: " + local);
            } else if (!antigo.has(chave)) {
                if (!onde.endsWith(".properties")) {
                    erros.add("restrição nova: " + local);
                }
            } else if (local.equals("$.properties.type")) {
                Set<String> faltam = tipos(antigo.get(chave));
                faltam.removeAll(tipos(novo.get(chave)));
                faltam.forEach(tipo -> erros.add("tipo removido: " + tipo));
            } else {
                erros.addAll(quebras(antigo.get(chave), novo.get(chave), local));
            }
        }
        return erros;
    }

    private static Set<String> tipos(JsonNode no) {
        Set<String> nomes = new TreeSet<>();
        no.get("enum").forEach(n -> nomes.add(n.asString()));
        return nomes;
    }

    private static Map<String, JsonNode> ramos(JsonNode esquema) {
        Map<String, JsonNode> ramos = new LinkedHashMap<>();
        esquema.get("allOf").forEach(r -> ramos.put(r.at("/if/properties/type/const").asString(), r.get("then")));
        return ramos;
    }

    /** Converte o modo binário para o estruturado, que é o que o esquema descreve. */
    private static JsonNode estruturado(EventoPublicado p) {
        ObjectNode no = JSON.createObjectNode();
        p.cabecalhos().forEach((nome, valor) -> {
            String atributo = nome.startsWith("ce_") ? nome.substring(3) : nome.equals("content-type") ? "datacontenttype" : nome;
            switch (atributo) {
                case "versaoenvio", "tentativas" -> no.put(atributo, Long.parseLong(valor));
                case "tardio" -> no.put(atributo, Boolean.parseBoolean(valor));
                default -> no.put(atributo, valor);
            }
        });
        no.set("data", JSON.readTree(p.dados()));
        return no;
    }

    private static List<?> erros(JsonNode evento) { return ESQUEMA.validate(evento.toString(), InputFormat.JSON); }

    private static String ler(String recurso) {
        try (InputStream in = EsquemaTest.class.getResourceAsStream(recurso)) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }
}
