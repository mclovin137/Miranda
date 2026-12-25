package miranda.reacao.aviso.actor;

import java.util.List;
import miranda.reacao.aviso.dao.AvisoDAO;
import miranda.reacao.aviso.dto.AvisoDTO;
import miranda.reacao.aviso.dto.AvisoEmRevisaoDTO;
import org.springframework.stereotype.Component;

@Component
public class ConsultarAvisosActor {

    private static final int LIMITE_DO_PAINEL = 100;
    private static final int LIMITE_DA_REVISAO = 200;

    private final AvisoDAO avisos;

    ConsultarAvisosActor(AvisoDAO avisos) {
        this.avisos = avisos;
    }

    public List<AvisoDTO> doEnvio(String envioId) {
        return avisos.doEnvio(envioId, LIMITE_DO_PAINEL).stream().map(a -> new AvisoDTO(a.tipo(), a.situacao(), a.atualizadoEm())).toList();
    }

    public List<AvisoEmRevisaoDTO> emRevisao() {
        return avisos.emRevisao(LIMITE_DA_REVISAO).stream()
                .map(a -> new AvisoEmRevisaoDTO(a.id(), a.envioId(), a.tipo(), a.tentativas(), a.motivo())).toList();
    }
}
