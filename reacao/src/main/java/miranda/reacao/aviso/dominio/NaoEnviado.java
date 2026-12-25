package miranda.reacao.aviso.dominio;

/** O canal garante que nada saiu, então tentar de novo é seguro. Qualquer outro erro deixa dúvida. */
public final class NaoEnviado extends RuntimeException {

    public NaoEnviado(String motivo) {
        super(motivo);
    }
}
