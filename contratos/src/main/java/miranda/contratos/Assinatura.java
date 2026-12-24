package miranda.contratos;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/** HMAC-SHA256 de "instante.corpo". O instante assinado limita a janela para repetir uma requisição capturada. */
public final class Assinatura {
    public static final Duration JANELA = Duration.ofMinutes(5);

    private Assinatura() {}

    public static String assinar(byte[] segredo, long instanteEpoch, byte[] corpo) {
        return HexFormat.of().formatHex(hmac(segredo, instanteEpoch, corpo));
    }

    public static boolean confere(byte[] segredo, long instanteEpoch, byte[] corpo, String assinaturaHex, Instant agora) {
        // Comparação sem subtração: um instante extremo não pode estourar e cair dentro da janela.
        long segundos = agora.getEpochSecond();
        if (instanteEpoch < segundos - JANELA.toSeconds() || instanteEpoch > segundos + JANELA.toSeconds()) {
            return false;
        }
        byte[] recebida;
        try {
            recebida = HexFormat.of().parseHex(assinaturaHex);
        } catch (IllegalArgumentException e) {
            return false;
        }
        return MessageDigest.isEqual(hmac(segredo, instanteEpoch, corpo), recebida);
    }

    private static byte[] hmac(byte[] segredo, long instanteEpoch, byte[] corpo) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(segredo, "HmacSHA256"));
            mac.update((instanteEpoch + ".").getBytes(StandardCharsets.UTF_8));
            return mac.doFinal(corpo);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }
}
