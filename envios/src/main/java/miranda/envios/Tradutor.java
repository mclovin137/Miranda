package miranda.envios;

import java.util.List;
import java.util.UUID;
import miranda.contratos.EventoEnvio;

/** Traduz o formato de uma transportadora para os fatos da Miranda. Um corpo pode trazer vários itens. */
interface Tradutor {
    String transportadora();

    List<Item> traduzir(byte[] corpo);

    sealed interface Item {
        record Fato(UUID eventoId, EventoEnvio evento) implements Item {}

        record Recusado(Motivo motivo, String detalhe) implements Item {}
    }

    enum Motivo { ENVIO_DESCONHECIDO, CODIGO_DESCONHECIDO, FORMATO_INVALIDO, HORARIO_FUTURO, ERRO_INTERNO }
}
