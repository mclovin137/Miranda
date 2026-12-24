package miranda.reacao;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** Guarda a mensagem em vez de mandar e-mail. Um canal real buscaria o contato em envios só na hora de enviar. */
@Component
class CanalSimulado implements Canal {
    static final String NOME = "simulado";

    private final JdbcClient jdbc;

    CanalSimulado(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void enviar(Aviso aviso) {
        String texto = switch (aviso.tipo()) {
            case "miranda.envio.SaiuParaEntrega" -> "Sua encomenda %s saiu para entrega.";
            case "miranda.envio.Ocorrencia" -> "Houve um problema com a encomenda %s. Estamos acompanhando.";
            case "miranda.envio.Entregue" -> "Sua encomenda %s foi entregue.";
            case "miranda.envio.DevolucaoSolicitada" -> "Remetente: pedimos a devolução da encomenda %s após três tentativas.";
            default -> throw new NaoEnviado("sem texto para " + aviso.tipo());
        };
        jdbc.sql("insert into mensagem_simulada (aviso_id, envio_id, texto) values (?, ?, ?)")
                .params(aviso.id(), aviso.envioId(), texto.formatted(aviso.envioId())).update();
    }
}
