package miranda.leitura.envio.rest;

import miranda.contratos.Envio;
import miranda.leitura.envio.actor.BuscarEnviosActor;
import miranda.leitura.envio.actor.DetalharEnvioActor;
import miranda.leitura.envio.dto.DetalheDTO;
import miranda.leitura.envio.dto.PaginaDTO;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Consulta pública do painel. Só leitura e sem dados pessoais. */
@RestController
class EnvioREST {

    private final BuscarEnviosActor buscar;
    private final DetalharEnvioActor detalhar;

    EnvioREST(BuscarEnviosActor buscar, DetalharEnvioActor detalhar) {
        this.buscar = buscar;
        this.detalhar = detalhar;
    }

    @GetMapping("/api/envios")
    ResponseEntity<PaginaDTO> buscar(@RequestParam(defaultValue = "") String numero, @RequestParam(defaultValue = "") String cidade,
                                     @RequestParam(required = false) Envio.Status status, @RequestParam(defaultValue = "") String apos) {
        return semCache(buscar.executar(numero, cidade, status, apos));
    }

    @GetMapping("/api/envios/{id}")
    ResponseEntity<DetalheDTO> detalhar(@PathVariable String id) {
        return semCache(detalhar.executar(id));
    }

    private static <T> ResponseEntity<T> semCache(T corpo) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(corpo);
    }
}
