package miranda.leitura.comum;

/** Recusa esperada. A mensagem vai para quem chamou: não pode levar dado pessoal nem o valor recebido. */
public class Recusa extends RuntimeException {

    private final MotivoDaRecusa motivo;

    public Recusa(MotivoDaRecusa motivo, String mensagem) {
        super(mensagem, null, false, false);
        this.motivo = motivo;
    }

    public MotivoDaRecusa motivo() {
        return motivo;
    }
}
