package miranda.leitura;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import miranda.contratos.Envio;
import miranda.leitura.configuracao.Configuracao;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Consulta pública do painel. Só leitura e sem dados pessoais. */
@RestController
class PainelController {
    private static final int PAGINA = 50;

    record EnvioNoPainel(String envioId, String transportadora, String cidadeDestino, Envio.Status status, int tentativas,
                         Instant ultimoEventoEm) {}

    record Pagina(List<EnvioNoPainel> envios, String proxima) {}

    record Fato(long versao, String tipo, Instant ocorridoEm, boolean tardio, Envio.Status status, JsonNode dados) {}

    record Detalhe(EnvioNoPainel envio, List<Fato> linhaDoTempo) {}

    private final JdbcClient jdbc;
    private final JsonMapper json;
    private final Reconstrucao reconstrucao;
    private final byte[] autorizacao;

    PainelController(JdbcClient jdbc, JsonMapper json, Reconstrucao reconstrucao, Configuracao configuracao) {
        this.jdbc = jdbc;
        this.json = json;
        this.reconstrucao = reconstrucao;
        this.autorizacao = ("Bearer " + configuracao.tokenInterno()).getBytes(StandardCharsets.UTF_8);
    }

    /** Número e cidade aceitam o começo do texto; {@code apos} recebe o valor de {@code proxima} da página anterior. */
    @GetMapping("/api/envios")
    ResponseEntity<Pagina> buscar(@RequestParam(defaultValue = "") String numero, @RequestParam(defaultValue = "") String cidade,
                                  @RequestParam(required = false) Envio.Status status, @RequestParam(defaultValue = "") String apos) {
        if (numero.length() > 40 || cidade.length() > 80 || apos.length() > 40 || (numero + cidade + apos).indexOf('\0') >= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        }
        List<EnvioNoPainel> lidos = jdbc.sql("""
                select * from painel_envio
                where envio_id like :numero and envio_id > :apos
                  and (:cidade = '%' or lower(cidade_destino) like :cidade)
                  and (:status::text is null or status = :status)
                order by envio_id limit :limite""")
                .param("numero", comecaCom(numero.strip().toUpperCase(Locale.ROOT)))
                .param("cidade", comecaCom(cidade.strip().toLowerCase(Locale.ROOT)))
                .param("status", status == null ? null : status.name())
                .param("apos", apos).param("limite", PAGINA + 1)
                .query(PainelController::ler).list();
        boolean haMais = lidos.size() > PAGINA;
        List<EnvioNoPainel> envios = haMais ? lidos.subList(0, PAGINA) : lidos;
        return semCache(new Pagina(envios, haMais ? envios.getLast().envioId() : null));
    }

    @GetMapping("/api/envios/{id}")
    ResponseEntity<Detalhe> detalhar(@PathVariable String id) {
        EnvioNoPainel envio = jdbc.sql("select * from painel_envio where envio_id = ?").param(id).query(PainelController::ler).optional()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        List<Fato> fatos = jdbc.sql("""
                select versao, tipo, ocorrido_em, tardio, status, dados::text as dados
                from linha_do_tempo where envio_id = ? order by versao""").param(id)
                .query((rs, i) -> new Fato(rs.getLong("versao"), rs.getString("tipo"),
                        rs.getObject("ocorrido_em", OffsetDateTime.class).toInstant(), rs.getBoolean("tardio"),
                        Envio.Status.valueOf(rs.getString("status")), json.readTree(rs.getString("dados")))).list();
        return semCache(new Detalhe(envio, fatos));
    }

    @PostMapping("/interno/reconstruir")
    Map<String, Long> reconstruir(@RequestHeader(name = "Authorization", defaultValue = "") String recebida) {
        if (!MessageDigest.isEqual(autorizacao, recebida.getBytes(StandardCharsets.UTF_8))) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        }
        return Map.of("fatos", reconstrucao.reconstruir());
    }

    private static <T> ResponseEntity<T> semCache(T corpo) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(corpo);
    }

    private static String comecaCom(String texto) {
        return texto.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
    }

    private static EnvioNoPainel ler(java.sql.ResultSet rs, int linha) throws java.sql.SQLException {
        OffsetDateTime ultimo = rs.getObject("ultimo_evento_em", OffsetDateTime.class);
        return new EnvioNoPainel(rs.getString("envio_id"), rs.getString("transportadora"), rs.getString("cidade_destino"),
                Envio.Status.valueOf(rs.getString("status")), rs.getInt("tentativas"), ultimo == null ? null : ultimo.toInstant());
    }
}
