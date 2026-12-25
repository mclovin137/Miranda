package miranda.envios.bruto.integracao;

import java.time.Instant;
import miranda.contratos.EventoEnvio;
import miranda.contratos.EventoEnvio.ChegouAoCentro;
import miranda.contratos.EventoEnvio.Coletado;
import miranda.contratos.EventoEnvio.Devolvido;
import miranda.contratos.EventoEnvio.EmTransito;
import miranda.contratos.EventoEnvio.Entregue;
import miranda.contratos.EventoEnvio.Ocorrencia;
import miranda.contratos.EventoEnvio.SaiuParaEntrega;
import miranda.contratos.EventoId;
import miranda.envios.bruto.dominio.Item;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

/** Veloz: manda id próprio e códigos em texto. */
@Component
class TradutorVeloz extends TradutorJson {
    @Override
    public String transportadora() {
        return "veloz";
    }

    @Override
    Item item(JsonNode no) {
        String envio = envio(no, "shipment");
        Instant quando = instante(no, "at");
        String cidade = opcional(no, "city", 120);
        String codigo = texto(no, "status", 40);
        EventoEnvio evento = switch (codigo) {
            case "PICKED_UP" -> new Coletado(envio, quando);
            case "IN_TRANSIT" -> new EmTransito(envio, quando, cidade);
            case "AT_HUB" -> new ChegouAoCentro(envio, quando, cidade);
            case "OUT_FOR_DELIVERY" -> new SaiuParaEntrega(envio, quando);
            case "FAILED_ABSENT" -> new Ocorrencia(envio, quando, EventoEnvio.Motivo.DESTINATARIO_AUSENTE);
            case "FAILED_ADDRESS" -> new Ocorrencia(envio, quando, EventoEnvio.Motivo.ENDERECO_NAO_ENCONTRADO);
            case "DAMAGED" -> new Ocorrencia(envio, quando, EventoEnvio.Motivo.AVARIA);
            case "DELIVERED" -> new Entregue(envio, quando);
            case "RETURNED" -> new Devolvido(envio, quando);
            default -> throw codigoDesconhecido(codigo);
        };
        return new Item.Fato(EventoId.daOrigem(transportadora(), texto(no, "id", 200)), evento);
    }
}
