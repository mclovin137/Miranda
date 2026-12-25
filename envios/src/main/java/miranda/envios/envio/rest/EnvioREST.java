package miranda.envios.envio.rest;

import java.util.List;
import miranda.envios.envio.actor.BuscarPorCpfActor;
import miranda.envios.envio.actor.CadastrarEnvioActor;
import miranda.envios.envio.actor.ExcluirDestinatarioActor;
import miranda.envios.envio.dominio.ResultadoDoCadastro;
import miranda.envios.envio.dto.BuscaPorCpfDTO;
import miranda.envios.envio.dto.NovoEnvioDTO;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Cadastro interno, protegido pelo token. O painel público fica na aplicação de leitura. */
@RestController
class EnvioREST {

    private final CadastrarEnvioActor cadastrar;
    private final BuscarPorCpfActor buscarPorCpf;
    private final ExcluirDestinatarioActor excluirDestinatario;

    EnvioREST(CadastrarEnvioActor cadastrar, BuscarPorCpfActor buscarPorCpf, ExcluirDestinatarioActor excluirDestinatario) {
        this.cadastrar = cadastrar;
        this.buscarPorCpf = buscarPorCpf;
        this.excluirDestinatario = excluirDestinatario;
    }

    /** 201 ao criar, 200 se o mesmo envio já existe, 409 se o id pertence a outro cadastro. */
    @PostMapping("/envios")
    ResponseEntity<Void> cadastrar(@RequestBody NovoEnvioDTO novo) {
        return ResponseEntity.status(cadastrar.executar(novo) == ResultadoDoCadastro.CRIADO ? HttpStatus.CREATED : HttpStatus.OK).build();
    }

    /** POST para o CPF não aparecer em URL nem em log de acesso. */
    @PostMapping("/envios/por-cpf")
    List<String> porCpf(@RequestBody BuscaPorCpfDTO busca) {
        return buscarPorCpf.executar(busca);
    }

    @DeleteMapping("/envios/{id}/destinatario")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void excluirDestinatario(@PathVariable String id) {
        excluirDestinatario.executar(id);
    }
}
