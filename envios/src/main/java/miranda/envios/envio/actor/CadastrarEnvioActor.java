package miranda.envios.envio.actor;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import miranda.contratos.EventoEnvio.Registrado;
import miranda.contratos.EventoId;
import miranda.envios.comum.MotivoDaRecusa;
import miranda.envios.comum.Recusa;
import miranda.envios.envio.dao.DestinatarioDAO;
import miranda.envios.envio.dao.EnvioDAO;
import miranda.envios.envio.dominio.Cadastro;
import miranda.envios.envio.dominio.ResultadoDoCadastro;
import miranda.envios.envio.dto.NovoEnvioDTO;
import miranda.envios.envio.service.CadastroService;
import miranda.envios.envio.service.CpfService;
import miranda.envios.historico.actor.RegistrarFatoActor;
import miranda.envios.historico.dominio.Origem;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class CadastrarEnvioActor {

    private final EnvioDAO envios;
    private final DestinatarioDAO destinatarios;
    private final CadastroService cadastro;
    private final CpfService cpf;
    private final RegistrarFatoActor registrar;
    private final Clock relogio;

    CadastrarEnvioActor(EnvioDAO envios, DestinatarioDAO destinatarios, CadastroService cadastro, CpfService cpf, RegistrarFatoActor registrar,
                        Clock relogio) {
        this.envios = envios;
        this.destinatarios = destinatarios;
        this.cadastro = cadastro;
        this.cpf = cpf;
        this.registrar = registrar;
        this.relogio = relogio;
    }

    /** Envio, pessoa e primeiro fato entram juntos ou não entram. */
    @Transactional
    public ResultadoDoCadastro executar(NovoEnvioDTO pedido) {
        Cadastro novo = cadastro.conferir(new Cadastro(pedido.id(), pedido.transportadora(), pedido.cidadeDestino()));
        if (!envios.criar(novo)) {
            if (!envios.buscar(novo.id()).equals(novo)) {
                throw new Recusa(MotivoDaRecusa.CONFLITO, "o id pertence a outro cadastro");
            }
            return ResultadoDoCadastro.JA_EXISTIA;
        }
        NovoEnvioDTO.DestinatarioDTO d = pedido.destinatario();
        if (d != null) {
            cadastro.conferirDestinatario(d.nome(), d.contato());
            destinatarios.vincular(novo.id(), d.nome(), d.contato(), cpf.hmac(d.cpf()));
        }
        Instant agora = relogio.instant().truncatedTo(ChronoUnit.MICROS);
        registrar.executar(EventoId.daOrigem("miranda-cadastro", novo.id()),
                new Registrado(novo.id(), agora, novo.transportadora(), novo.cidadeDestino()), Origem.miranda("cadastro", null));
        return ResultadoDoCadastro.CRIADO;
    }
}
