package miranda.leitura.envio.builder;

import java.util.List;
import miranda.leitura.envio.dominio.EnvioNoPainel;
import miranda.leitura.envio.dominio.FatoNaLinha;
import miranda.leitura.envio.dto.DetalheDTO;
import miranda.leitura.envio.dto.EnvioNoPainelDTO;
import miranda.leitura.envio.dto.PaginaDTO;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

@Component
public class PainelBuilder {

    private final JsonMapper json;

    PainelBuilder(JsonMapper json) {
        this.json = json;
    }

    public EnvioNoPainelDTO envio(EnvioNoPainel e) {
        return new EnvioNoPainelDTO(e.envioId(), e.transportadora(), e.cidadeDestino(), e.status(), e.tentativas(), e.ultimoEventoEm());
    }

    public PaginaDTO pagina(List<EnvioNoPainel> envios, boolean haMais) {
        return new PaginaDTO(envios.stream().map(this::envio).toList(), haMais ? envios.getLast().envioId() : null);
    }

    public DetalheDTO detalhe(EnvioNoPainel envio, List<FatoNaLinha> fatos) {
        return new DetalheDTO(envio(envio), fatos.stream()
                .map(f -> new DetalheDTO.Fato(f.versao(), f.tipo(), f.ocorridoEm(), f.tardio(), f.status(), json.readTree(f.dados()))).toList());
    }
}
