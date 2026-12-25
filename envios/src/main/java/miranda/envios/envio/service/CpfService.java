package miranda.envios.envio.service;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import miranda.envios.comum.Recusa;
import miranda.envios.configuracao.Configuracao;
import org.springframework.stereotype.Service;

/** O banco só conhece o HMAC do CPF, com a chave fora dele. */
@Service
public class CpfService {

    private final SecretKeySpec chave;

    CpfService(Configuracao configuracao) {
        this.chave = new SecretKeySpec(configuracao.chaveCpf().getBytes(StandardCharsets.UTF_8), "HmacSHA256");
    }

    public byte[] hmac(String cpf) {
        String digitos = cpf == null ? "" : cpf.replaceAll("[.\\-\\s]", "");
        if (!digitos.matches("[0-9]{11}")) {
            throw Recusa.campoInvalido("cpf");
        }
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(chave);
            return mac.doFinal(digitos.getBytes(StandardCharsets.US_ASCII));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }
}
