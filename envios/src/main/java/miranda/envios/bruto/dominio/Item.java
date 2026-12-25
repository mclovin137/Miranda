package miranda.envios.bruto.dominio;

import java.util.UUID;
import miranda.contratos.EventoEnvio;

/** Um corpo pode trazer vários itens, e um inválido não perde os outros. */
public sealed interface Item {

    record Fato(UUID eventoId, EventoEnvio evento) implements Item {}

    record Recusado(MotivoDaRevisao motivo, String detalhe) implements Item {}
}
