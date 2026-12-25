package miranda.envios.historico.dominio;

/** De onde veio o fato. {@code transportadora} nula: fato criado pela própria Miranda. */
public record Origem(String nome, String transportadora, Long eventoBrutoId, String traceparent) {

    public static Origem transportadora(String transportadora, long eventoBrutoId, String traceparent) {
        return new Origem("/transportadoras/" + transportadora, transportadora, eventoBrutoId, traceparent);
    }

    public static Origem miranda(String modulo, String traceparent) {
        return new Origem("/miranda/" + modulo, null, null, traceparent);
    }

    /** Uma transportadora só fala dos próprios envios; para ela, o envio de outra não existe. */
    public boolean podeFalarDe(String donaDoEnvio) {
        return transportadora == null || transportadora.equals(donaDoEnvio);
    }
}
