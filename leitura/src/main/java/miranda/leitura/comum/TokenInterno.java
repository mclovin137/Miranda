package miranda.leitura.comum;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import miranda.leitura.configuracao.Configuracao;
import org.springframework.stereotype.Component;

/** Protege as rotas internas. A comparação leva o mesmo tempo para qualquer token errado. */
@Component
public class TokenInterno {

    private final byte[] esperado;

    TokenInterno(Configuracao configuracao) {
        this.esperado = ("Bearer " + configuracao.tokenInterno()).getBytes(StandardCharsets.UTF_8);
    }

    public void exigir(String autorizacao) {
        if (!MessageDigest.isEqual(esperado, autorizacao.getBytes(StandardCharsets.UTF_8))) {
            throw new Recusa(MotivoDaRecusa.NAO_AUTORIZADO, "token ausente ou inválido");
        }
    }
}
