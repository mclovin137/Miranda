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
import miranda.envios.bruto.dominio.MotivoDaRevisao;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

/** Rota Sul: não manda id; o conteúdo normalizado identifica o fato. */
@Component
class TradutorRotaSul extends TradutorJson {
    @Override
    public String transportadora() {
        return "rotasul";
    }

    @Override
    Item item(JsonNode no) {
        String envio = envio(no, "pedido");
        Instant quando = instante(no, "data");
        String cidade = opcional(no, "cidade", 120);
        if (!no.path("ocorrencia").isInt()) {
            throw new ItemRecusado(MotivoDaRevisao.FORMATO_INVALIDO, "campo ocorrencia");
        }
        int codigo = no.path("ocorrencia").asInt();
        EventoEnvio evento = switch (codigo) {
            case 10 -> new Coletado(envio, quando);
            case 20 -> new EmTransito(envio, quando, cidade);
            case 30 -> new ChegouAoCentro(envio, quando, cidade);
            case 40 -> new SaiuParaEntrega(envio, quando);
            case 51 -> new Ocorrencia(envio, quando, EventoEnvio.Motivo.DESTINATARIO_AUSENTE);
            case 52 -> new Ocorrencia(envio, quando, EventoEnvio.Motivo.ENDERECO_NAO_ENCONTRADO);
            case 53 -> new Ocorrencia(envio, quando, EventoEnvio.Motivo.AVARIA);
            case 60 -> new Entregue(envio, quando);
            case 70 -> new Devolvido(envio, quando);
            default -> throw codigoDesconhecido(Integer.toString(codigo));
        };
        return new Item.Fato(EventoId.doConteudo(transportadora(), envio, Integer.toString(codigo), quando, cidade), evento);
    }
}
