package miranda.contratos;

import java.time.Instant;

/** Fatos de um envio. A hierarquia fechada obriga cada switch a tratar um tipo novo. */
public sealed interface EventoEnvio {
    String envioId();

    /** Quando o fato aconteceu, segundo a origem (não quando chegou à Miranda). */
    Instant ocorridoEm();

    /** Cadastro do envio na Miranda. É o primeiro fato e não mexe no relógio do rastreamento. */
    record Registrado(String envioId, Instant ocorridoEm, String transportadora, String cidadeDestino) implements EventoEnvio {}

    record Coletado(String envioId, Instant ocorridoEm) implements EventoEnvio {}

    record EmTransito(String envioId, Instant ocorridoEm, String local) implements EventoEnvio {}

    record ChegouAoCentro(String envioId, Instant ocorridoEm, String local) implements EventoEnvio {}

    record SaiuParaEntrega(String envioId, Instant ocorridoEm) implements EventoEnvio {}

    record Ocorrencia(String envioId, Instant ocorridoEm, Motivo motivo) implements EventoEnvio {}

    record Entregue(String envioId, Instant ocorridoEm) implements EventoEnvio {}

    /** Decisão da Miranda (terceira tentativa sem sucesso); a devolução física é {@link Devolvido}. */
    record DevolucaoSolicitada(String envioId, Instant ocorridoEm) implements EventoEnvio {}

    record Devolvido(String envioId, Instant ocorridoEm) implements EventoEnvio {}

    enum Motivo {
        DESTINATARIO_AUSENTE(true),
        ENDERECO_NAO_ENCONTRADO(true),
        AVARIA(false);

        private final boolean tentativaDeEntrega;

        Motivo(boolean tentativaDeEntrega) {
            this.tentativaDeEntrega = tentativaDeEntrega;
        }

        /** Avaria em trânsito é ocorrência, mas ninguém tentou entregar. */
        public boolean contaTentativa() {
            return tentativaDeEntrega;
        }
    }
}
