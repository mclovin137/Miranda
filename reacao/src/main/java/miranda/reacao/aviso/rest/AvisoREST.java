package miranda.reacao.aviso.rest;

import java.util.List;
import miranda.reacao.aviso.actor.ConsultarAvisosActor;
import miranda.reacao.aviso.actor.ReenviarAvisoActor;
import miranda.reacao.aviso.dto.AvisoDTO;
import miranda.reacao.aviso.dto.AvisoEmRevisaoDTO;
import miranda.reacao.comum.TokenInterno;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
class AvisoREST {

    private final ConsultarAvisosActor consultar;
    private final ReenviarAvisoActor reenviar;
    private final TokenInterno token;

    AvisoREST(ConsultarAvisosActor consultar, ReenviarAvisoActor reenviar, TokenInterno token) {
        this.consultar = consultar;
        this.reenviar = reenviar;
        this.token = token;
    }

    @GetMapping("/api/avisos")
    List<AvisoDTO> doEnvio(@RequestParam String envio) {
        return consultar.doEnvio(envio);
    }

    @GetMapping("/interno/avisos/revisao")
    List<AvisoEmRevisaoDTO> emRevisao(@RequestHeader(name = "Authorization", defaultValue = "") String autorizacao) {
        token.exigir(autorizacao);
        return consultar.emRevisao();
    }

    @PostMapping("/interno/avisos/{id}/reenviar")
    @ResponseStatus(HttpStatus.ACCEPTED)
    void reenviar(@PathVariable long id, @RequestHeader(name = "Authorization", defaultValue = "") String autorizacao) {
        token.exigir(autorizacao);
        reenviar.executar(id);
    }
}
