package miranda.reacao;

/** Por onde o aviso sai. */
interface Canal {
    record Aviso(long id, String envioId, String tipo, int tentativas) {}

    /** O canal garante que nada saiu, então tentar de novo é seguro. Qualquer outro erro deixa dúvida. */
    final class NaoEnviado extends RuntimeException {
        NaoEnviado(String motivo) {
            super(motivo);
        }
    }

    void enviar(Aviso aviso) throws NaoEnviado;
}
