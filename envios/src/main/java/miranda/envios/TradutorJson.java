package miranda.envios;

import java.time.DateTimeException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Parte comum dos tradutores JSON: objeto único ou lista, e item inválido isolado sem perder os outros. */
abstract class TradutorJson implements Tradutor {
    private static final int ITENS_POR_CORPO = 1000;
    private static final int TAMANHO_DO_ID = 40;
    private static final JsonMapper JSON = JsonMapper.builder().enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS).build();

    static final class Recusa extends RuntimeException {
        private final Motivo motivo;

        Recusa(Motivo motivo, String detalhe) {
            super(detalhe, null, false, false);
            this.motivo = motivo;
        }
    }

    abstract Item item(JsonNode no);

    @Override
    public final List<Item> traduzir(byte[] corpo) {
        JsonNode raiz;
        try {
            raiz = JSON.readTree(corpo);
        } catch (JacksonException e) {
            return List.of(new Item.Recusado(Motivo.FORMATO_INVALIDO, "JSON inválido"));
        }
        if (!raiz.isArray()) {
            return List.of(traduzirItem(raiz));
        }
        if (raiz.isEmpty() || raiz.size() > ITENS_POR_CORPO) {
            return List.of(new Item.Recusado(Motivo.FORMATO_INVALIDO, "lote com " + raiz.size() + " itens"));
        }
        List<Item> itens = new ArrayList<>(raiz.size());
        raiz.forEach(no -> itens.add(traduzirItem(no)));
        return itens;
    }

    private Item traduzirItem(JsonNode no) {
        try {
            return item(no);
        } catch (Recusa e) {
            return new Item.Recusado(e.motivo, e.getMessage());
        }
    }

    static String texto(JsonNode no, String campo, int maximo) {
        JsonNode valor = no.path(campo);
        if (!valor.isString() || valor.asString().isBlank() || valor.asString().length() > maximo || valor.asString().indexOf('\0') >= 0) {
            throw new Recusa(Motivo.FORMATO_INVALIDO, "campo " + campo);
        }
        return valor.asString();
    }

    static String envio(JsonNode no, String campo) {
        return texto(no, campo, TAMANHO_DO_ID);
    }

    static String opcional(JsonNode no, String campo, int maximo) {
        return no.path(campo).isMissingNode() || no.path(campo).isNull() ? null : texto(no, campo, maximo);
    }

    /** Microssegundos: a precisão do PostgreSQL. Sem o corte, o estado em memória divergiria do reconstruído. */
    static Instant instante(JsonNode no, String campo) {
        try {
            Instant instante = OffsetDateTime.parse(texto(no, campo, 40)).toInstant().truncatedTo(ChronoUnit.MICROS);
            if (instante.isBefore(Instant.EPOCH)) {
                throw new Recusa(Motivo.FORMATO_INVALIDO, "campo " + campo);
            }
            return instante;
        } catch (DateTimeException e) {
            throw new Recusa(Motivo.FORMATO_INVALIDO, "campo " + campo);
        }
    }

    static Recusa codigoDesconhecido(String codigo) {
        return new Recusa(Motivo.CODIGO_DESCONHECIDO, "código " + codigo);
    }
}
