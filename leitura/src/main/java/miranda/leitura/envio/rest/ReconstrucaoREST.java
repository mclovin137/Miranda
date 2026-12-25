package miranda.leitura.envio.rest;

import miranda.leitura.comum.TokenInterno;
import miranda.leitura.envio.actor.ReconstruirPainelActor;
import miranda.leitura.envio.dto.ReconstrucaoDTO;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

@RestController
class ReconstrucaoREST {

    private final TokenInterno token;
    private final ReconstruirPainelActor reconstruir;

    ReconstrucaoREST(TokenInterno token, ReconstruirPainelActor reconstruir) {
        this.token = token;
        this.reconstruir = reconstruir;
    }

    @PostMapping("/interno/reconstruir")
    ReconstrucaoDTO reconstruir(@RequestHeader(name = "Authorization", defaultValue = "") String autorizacao) {
        token.exigir(autorizacao);
        return reconstruir.executar();
    }
}
