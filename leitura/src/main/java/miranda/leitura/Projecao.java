package miranda.leitura;

import java.time.Duration;
import java.time.ZoneOffset;
import miranda.contratos.EventoEnvio.Registrado;
import miranda.contratos.EventoPublicado;
import miranda.contratos.Eventos;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Aplica um fato ao painel. Repetir ou trocar a ordem não muda o resultado final: a linha do tempo é única por
 * versão, e o estado só avança para uma versão maior.
 */
@Component
class Projecao {
    private static final String REGISTRADO = Eventos.PREFIXO + Registrado.class.getSimpleName();

    private final JdbcClient jdbc;

    private final Duration retencao;

    Projecao(JdbcClient jdbc, @Value("${miranda.retencao-envios}") Duration retencao) {
        this.jdbc = jdbc;
        this.retencao = retencao;
    }

    /** Acompanha a limpeza de demonstração de envios. Desligada quando não há retenção configurada. */
    @Scheduled(cron = "0 45 3 * * *")
    @Transactional
    public void limpar() {
        if (retencao == null) {
            return;
        }
        double segundos = retencao.toSeconds();
        jdbc.sql("""
                delete from painel_envio p where not exists (
                    select 1 from linha_do_tempo l where l.envio_id = p.envio_id and l.projetado_em > now() - make_interval(secs => ?))""")
                .param(segundos).update();
        jdbc.sql("delete from linha_do_tempo l where not exists (select 1 from painel_envio p where p.envio_id = l.envio_id)").update();
    }

    void aplicar(EventoPublicado e) {
        int novo = jdbc.sql("""
                insert into linha_do_tempo (envio_id, versao, tipo, ocorrido_em, tardio, status, dados)
                values (?, ?, ?, ?, ?, ?, ?::jsonb) on conflict do nothing""")
                .params(e.envioId(), e.versao(), e.tipo(), e.ocorridoEm().atOffset(ZoneOffset.UTC), e.tardio(), e.status().name(), e.dados())
                .update();
        if (novo == 0) {
            return;
        }
        Registrado cadastro = REGISTRADO.equals(e.tipo()) ? (Registrado) e.evento() : null;
        boolean moveRelogio = !e.tardio() && e.origem().startsWith("/transportadoras/");
        jdbc.sql("""
                insert into painel_envio as p (envio_id, transportadora, cidade_destino, status, tentativas, ultimo_evento_em, versao)
                values (:id, :transportadora, :cidade, :status, :tentativas, :quando::timestamptz, :versao)
                on conflict (envio_id) do update set
                    transportadora = coalesce(excluded.transportadora, p.transportadora),
                    cidade_destino = coalesce(excluded.cidade_destino, p.cidade_destino),
                    status = case when excluded.versao > p.versao then excluded.status else p.status end,
                    tentativas = greatest(excluded.tentativas, p.tentativas),
                    ultimo_evento_em = greatest(excluded.ultimo_evento_em, p.ultimo_evento_em),
                    versao = greatest(excluded.versao, p.versao)""")
                .param("id", e.envioId())
                .param("transportadora", cadastro == null ? null : cadastro.transportadora())
                .param("cidade", cadastro == null ? null : cadastro.cidadeDestino())
                .param("status", e.status().name())
                .param("tentativas", e.tentativas())
                .param("quando", moveRelogio ? e.ocorridoEm().toString() : null)
                .param("versao", e.versao())
                .update();
    }
}
