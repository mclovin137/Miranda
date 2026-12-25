package miranda.leitura.comum;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import org.apache.kafka.clients.consumer.ConsumerRecord;

public final class Cabecalhos {

    private Cabecalhos() {}

    public static Map<String, String> ler(ConsumerRecord<?, ?> mensagem) {
        Map<String, String> c = new LinkedHashMap<>();
        mensagem.headers().forEach(h -> c.put(h.key(), h.value() == null ? "" : new String(h.value(), StandardCharsets.UTF_8)));
        return c;
    }
}
