package miranda.leitura.envio.service;

import java.util.List;
import java.util.Locale;
import miranda.contratos.EventoEnvio.Registrado;
import miranda.contratos.EventoPublicado;
import miranda.contratos.Eventos;
import miranda.leitura.comum.MotivoDaRecusa;
import miranda.leitura.comum.Recusa;
import miranda.leitura.envio.dominio.Busca;
import miranda.leitura.envio.dominio.EnvioNoPainel;
import miranda.leitura.envio.dominio.Projecao;
import org.springframework.stereotype.Service;

@Service
public class PainelService {

    private static final int PAGINA = 50;
    private static final String REGISTRADO = Eventos.PREFIXO + Registrado.class.getSimpleName();

    public Busca conferir(Busca b) {
        if (b.numero().length() > 40 || b.cidade().length() > 80 || b.apos().length() > 40 || (b.numero() + b.cidade() + b.apos()).indexOf('\0') >= 0) {
            throw new Recusa(MotivoDaRecusa.ENTRADA_INVALIDA, "filtro inválido");
        }
        return new Busca(b.numero().strip().toUpperCase(Locale.ROOT), b.cidade().strip().toLowerCase(Locale.ROOT), b.status(), b.apos());
    }

    /** Uma linha além da página diz se há próxima. */
    public int linhasAPedir() {
        return PAGINA + 1;
    }

    public List<EnvioNoPainel> cortar(List<EnvioNoPainel> lidos) {
        return lidos.size() > PAGINA ? lidos.subList(0, PAGINA) : lidos;
    }

    public boolean haMais(List<EnvioNoPainel> lidos) {
        return lidos.size() > PAGINA;
    }

    /** Só fato da transportadora, e não tardio, mexe no relógio do rastreamento. */
    public Projecao projetar(EventoPublicado e) {
        boolean moveRelogio = !e.tardio() && e.origem().startsWith("/transportadoras/");
        // Só o cadastro precisa ser aberto: um tipo que esta versão não conhece ainda entra na linha do tempo.
        Registrado cadastro = REGISTRADO.equals(e.tipo()) ? (Registrado) e.evento() : null;
        return new Projecao(e, cadastro == null ? null : cadastro.transportadora(), cadastro == null ? null : cadastro.cidadeDestino(),
                moveRelogio ? e.ocorridoEm() : null);
    }
}
