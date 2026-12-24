package miranda.reacao;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
class AvisosController {
    record AvisoNoPainel(String tipo, String situacao, Instant atualizadoEm) {}

    record EmRevisao(long id, String envioId, String tipo, int tentativas, String motivo) {}

    private final JdbcClient jdbc;
    private final byte[] autorizacao;

    AvisosController(JdbcClient jdbc, Configuracao configuracao) {
        this.jdbc = jdbc;
        this.autorizacao = ("Bearer " + configuracao.tokenInterno()).getBytes(StandardCharsets.UTF_8);
    }

    /** Público: diz que houve aviso, sem destinatário nem texto. */
    @GetMapping("/api/avisos")
    List<AvisoNoPainel> doEnvio(@RequestParam String envio) {
        return jdbc.sql("select tipo, situacao, atualizado_em from aviso where envio_id = ? order by id limit 100").param(envio)
                .query((rs, i) -> new AvisoNoPainel(rs.getString("tipo"), rs.getString("situacao"),
                        rs.getObject("atualizado_em", OffsetDateTime.class).toInstant())).list();
    }

    record Alerta(String status, Instant desde, Instant criadoEm) {}

    @GetMapping("/api/alertas")
    List<Alerta> alertas(@RequestParam String envio) {
        return jdbc.sql("select status, desde, criado_em from alerta_prazo where envio_id = ? order by desde limit 100").param(envio)
                .query((rs, i) -> new Alerta(rs.getString("status"), rs.getObject("desde", OffsetDateTime.class).toInstant(),
                        rs.getObject("criado_em", OffsetDateTime.class).toInstant())).list();
    }

    @GetMapping("/interno/avisos/revisao")
    ResponseEntity<List<EmRevisao>> emRevisao(@RequestHeader(name = "Authorization", defaultValue = "") String recebida) {
        if (!autorizado(recebida)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        return ResponseEntity.ok(jdbc.sql("""
                select id, envio_id, tipo, tentativas, motivo from aviso where situacao = 'REVISAO' order by id limit 200""")
                .query(EmRevisao.class).list());
    }

    /** Alguém conferiu que o aviso não saiu e decidiu mandar de novo. */
    @PostMapping("/interno/avisos/{id}/reenviar")
    ResponseEntity<Void> reenviar(@PathVariable long id, @RequestHeader(name = "Authorization", defaultValue = "") String recebida) {
        if (!autorizado(recebida)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        int mudou = jdbc.sql("""
                update aviso set situacao = 'PENDENTE', tentativas = 0, disponivel_em = now(), atualizado_em = now(), motivo = null
                where id = ? and situacao = 'REVISAO'""").param(id).update();
        return ResponseEntity.status(mudou == 1 ? HttpStatus.ACCEPTED : HttpStatus.CONFLICT).build();
    }

    private boolean autorizado(String recebida) {
        return MessageDigest.isEqual(autorizacao, recebida.getBytes(StandardCharsets.UTF_8));
    }
}
