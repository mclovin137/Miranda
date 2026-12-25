package miranda.envios.envio.service;

import java.util.Set;
import miranda.envios.comum.Recusa;
import miranda.envios.configuracao.Configuracao;
import miranda.envios.envio.dominio.Cadastro;
import org.springframework.stereotype.Service;

@Service
public class CadastroService {

    private final Set<String> transportadoras;

    CadastroService(Configuracao configuracao) {
        this.transportadoras = Set.copyOf(configuracao.webhook().segredos().keySet());
    }

    /** Só entra transportadora com segredo configurado: de outra, nenhum evento seria aceito. */
    public Cadastro conferir(Cadastro c) {
        exigir(c.id(), 40, "id");
        exigir(c.transportadora(), 60, "transportadora");
        exigir(c.cidadeDestino(), 80, "cidadeDestino");
        if (!transportadoras.contains(c.transportadora())) {
            throw Recusa.campoInvalido("transportadora");
        }
        return c;
    }

    public void conferirDestinatario(String nome, String contato) {
        exigir(nome, 120, "destinatario.nome");
        exigir(contato, 160, "destinatario.contato");
    }

    private static void exigir(String valor, int maximo, String campo) {
        if (valor == null || valor.isBlank() || valor.length() > maximo || valor.indexOf('\0') >= 0) {
            throw Recusa.campoInvalido(campo);
        }
    }
}
