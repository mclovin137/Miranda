package miranda.envios.envio.actor;

import java.util.List;
import miranda.envios.envio.dao.DestinatarioDAO;
import miranda.envios.envio.dto.BuscaPorCpfDTO;
import miranda.envios.envio.service.CpfService;
import org.springframework.stereotype.Component;

@Component
public class BuscarPorCpfActor {

    private final DestinatarioDAO destinatarios;
    private final CpfService cpf;

    BuscarPorCpfActor(DestinatarioDAO destinatarios, CpfService cpf) {
        this.destinatarios = destinatarios;
        this.cpf = cpf;
    }

    public List<String> executar(BuscaPorCpfDTO busca) {
        return destinatarios.enviosDoCpf(cpf.hmac(busca.cpf()));
    }
}
