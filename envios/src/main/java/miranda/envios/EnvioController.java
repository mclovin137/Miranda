package miranda.envios;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import miranda.contratos.EventoEnvio.Registrado;
import miranda.contratos.EventoId;
import miranda.contratos.EventoPublicado;
import miranda.envios.EnvioServico.Origem;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** Cadastro e consulta internos, protegidos pelo token. O painel público fica na aplicação de leitura. */
@RestController
class EnvioController {
    record Destinatario(String nome, String contato, String cpf) {}

    record NovoEnvio(String id, String transportadora, String cidadeDestino, Destinatario destinatario) {}

    record BuscaPorCpf(String cpf) {}

    private final JdbcClient jdbc;
    private final EnvioServico envios;
    private final Configuracao configuracao;
    private final Clock relogio;

    EnvioController(JdbcClient jdbc, EnvioServico envios, Configuracao configuracao, Clock relogio) {
        this.jdbc = jdbc;
        this.envios = envios;
        this.configuracao = configuracao;
        this.relogio = relogio;
    }

    /** 201 ao criar, 200 se o mesmo envio já existe, 409 se o id pertence a outro cadastro. */
    @PostMapping("/envios")
    @Transactional
    public ResponseEntity<Void> cadastrar(@RequestBody NovoEnvio novo) {
        exigir(novo.id(), 40, "id");
        exigir(novo.transportadora(), 60, "transportadora");
        exigir(novo.cidadeDestino(), 80, "cidadeDestino");
        if (!configuracao.webhook().segredos().containsKey(novo.transportadora())) {
            throw invalido("transportadora");
        }
        int criado = jdbc.sql("insert into envio (id, transportadora, cidade_destino) values (?, ?, ?) on conflict do nothing")
                .params(novo.id(), novo.transportadora(), novo.cidadeDestino()).update();
        if (criado == 0) {
            boolean igual = jdbc.sql("select transportadora = ? and cidade_destino = ? from envio where id = ?")
                    .params(novo.transportadora(), novo.cidadeDestino(), novo.id()).query(Boolean.class).single();
            return ResponseEntity.status(igual ? HttpStatus.OK : HttpStatus.CONFLICT).build();
        }
        if (novo.destinatario() != null) {
            vincular(novo.id(), novo.destinatario());
        }
        Instant agora = relogio.instant().truncatedTo(ChronoUnit.MICROS);
        envios.registrar(EventoId.daOrigem("miranda-cadastro", novo.id()),
                new Registrado(novo.id(), agora, novo.transportadora(), novo.cidadeDestino()), Origem.miranda("cadastro", null));
        return ResponseEntity.status(HttpStatus.CREATED).build();
    }

    @GetMapping("/envios/{id}/historico")
    List<EventoPublicado> historico(@PathVariable String id) {
        List<EventoPublicado> historico = envios.historico(id);
        if (historico.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        return historico;
    }

    record FatoGravado(long posicao, EventoPublicado evento) {}

    /** Todo o histórico em páginas, para reconstruir projeções sem passar pelo Kafka. */
    @GetMapping("/interno/historico")
    List<FatoGravado> tudo(@RequestParam(defaultValue = "0") long apos, @RequestParam(defaultValue = "1000") int limite) {
        return jdbc.sql("select posicao, " + EnvioServico.COLUNAS + " from envio_evento where posicao > ? order by posicao limit ?")
                .params(apos, Math.clamp(limite, 1, 5000))
                .query((rs, i) -> new FatoGravado(rs.getLong("posicao"), EnvioServico.ler(rs, i))).list();
    }

    /** POST para o CPF não aparecer em URL nem em log de acesso. */
    @PostMapping("/envios/por-cpf")
    List<String> porCpf(@RequestBody BuscaPorCpf busca) {
        return jdbc.sql("select e.id from envio e join destinatario d on d.id = e.destinatario_id where d.cpf_hmac = ? order by e.id")
                .param(hmacDoCpf(busca.cpf())).query(String.class).list();
    }

    /** Exclusão pedida pelo titular: apaga a pessoa e preserva os fatos do envio. */
    @DeleteMapping("/envios/{id}/destinatario")
    ResponseEntity<Void> excluirDestinatario(@PathVariable String id) {
        int apagados = jdbc.sql("delete from destinatario where id = (select destinatario_id from envio where id = ?)").param(id).update();
        return apagados == 0 ? ResponseEntity.notFound().build() : ResponseEntity.noContent().build();
    }

    private void vincular(String envioId, Destinatario d) {
        exigir(d.nome(), 120, "destinatario.nome");
        exigir(d.contato(), 160, "destinatario.contato");
        UUID id = UUID.randomUUID();
        jdbc.sql("insert into destinatario (id, nome, contato, cpf_hmac) values (?, ?, ?, ?)")
                .params(id, d.nome(), d.contato(), hmacDoCpf(d.cpf())).update();
        jdbc.sql("update envio set destinatario_id = ? where id = ?").params(id, envioId).update();
    }

    private byte[] hmacDoCpf(String cpf) {
        String digitos = cpf == null ? "" : cpf.replaceAll("[.\\-\\s]", "");
        if (!digitos.matches("[0-9]{11}")) {
            throw invalido("cpf");
        }
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(configuracao.chaveCpf().getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return mac.doFinal(digitos.getBytes(StandardCharsets.US_ASCII));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void exigir(String valor, int maximo, String campo) {
        if (valor == null || valor.isBlank() || valor.length() > maximo || valor.indexOf('\0') >= 0) {
            throw invalido(campo);
        }
    }

    private static ResponseStatusException invalido(String campo) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, "campo inválido: " + campo);
    }
}
