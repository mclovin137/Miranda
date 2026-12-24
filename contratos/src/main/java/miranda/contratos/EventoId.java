package miranda.contratos;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.UUID;

/** Id do evento: o mesmo fato da mesma origem produz sempre o mesmo UUID. */
public final class EventoId {
    private EventoId() {}

    /** A origem enviou um id. Ele só é único dentro da transportadora, por isso ela entra no cálculo. */
    public static UUID daOrigem(String transportadora, String idExterno) {
        return calcular("origem", transportadora, idExterno);
    }

    /** A origem não enviou id: o conteúdo já normalizado identifica o fato. */
    public static UUID doConteudo(String transportadora, String envioId, String codigo, Instant ocorridoEm, String detalhe) {
        return calcular("conteudo", transportadora, envioId, codigo, ocorridoEm.toString(), detalhe == null ? "" : detalhe);
    }

    private static UUID calcular(String... partes) {
        try {
            MessageDigest sha = MessageDigest.getInstance("SHA-256");
            for (String parte : partes) {
                byte[] bytes = parte.getBytes(StandardCharsets.UTF_8);
                // O tamanho antes de cada parte impede que ("ab","c") e ("a","bc") colidam.
                sha.update(ByteBuffer.allocate(4).putInt(bytes.length).array());
                sha.update(bytes);
            }
            ByteBuffer resumo = ByteBuffer.wrap(sha.digest());
            long alto = (resumo.getLong() & 0xffffffffffff0fffL) | 0x8000L; // UUID versão 8 (RFC 9562)
            long baixo = (resumo.getLong() & 0x3fffffffffffffffL) | 0x8000000000000000L;
            return new UUID(alto, baixo);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
