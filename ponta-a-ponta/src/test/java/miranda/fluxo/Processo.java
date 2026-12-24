package miranda.fluxo;

import java.io.IOException;
import java.net.ServerSocket;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Processo do sistema operacional que pode ser morto sem aviso e iniciado de novo com a mesma configuração. */
final class Processo implements AutoCloseable {
    private final String nome;
    private final List<String> comando;
    private final Map<String, String> ambiente;
    private final Path log;
    private Process processo;

    private Processo(String nome, List<String> comando, Map<String, String> ambiente, Path pasta) {
        this.nome = nome;
        this.comando = comando;
        this.ambiente = ambiente;
        this.log = pasta.resolve(nome + ".log");
    }

    static Processo aplicacao(String nome, Map<String, String> ambiente, Path pasta) {
        Path jar = Path.of("..", nome, "target", nome + "-0.1.0.jar").toAbsolutePath().normalize();
        if (!Files.exists(jar)) {
            throw new IllegalStateException("falta " + jar + ": rode mvn verify na raiz");
        }
        return new Processo(nome, java("-Xmx256m", "-jar", jar.toString()), ambiente, pasta).iniciar();
    }

    /** Broker Kafka em modo KRaft, com dados em disco: ao voltar, encontra o que já tinha confirmado. */
    static Processo kafka(int porta, Path pasta) throws IOException, InterruptedException {
        int controle = portaLivre();
        Path config = pasta.resolve("kafka.properties");
        Files.writeString(config, """
                process.roles=broker,controller
                node.id=1
                controller.quorum.voters=1@localhost:%2$d
                listeners=PLAINTEXT://localhost:%1$d,CONTROLLER://localhost:%2$d
                advertised.listeners=PLAINTEXT://localhost:%1$d
                listener.security.protocol.map=PLAINTEXT:PLAINTEXT,CONTROLLER:PLAINTEXT
                controller.listener.names=CONTROLLER
                inter.broker.listener.name=PLAINTEXT
                offsets.topic.replication.factor=1
                offsets.topic.num.partitions=5
                transaction.state.log.replication.factor=1
                transaction.state.log.min.isr=1
                group.initial.rebalance.delay.ms=0
                auto.create.topics.enable=false
                log.dirs=%3$s
                """.formatted(porta, controle, pasta.resolve("kafka-dados").toString().replace('\\', '/')));
        String cp = System.getProperty("java.class.path");
        Processo formatar = new Processo("kafka-formatar", java("-cp", cp, "kafka.tools.StorageTool", "format",
                "-t", "MirandaTesteKafka00001", "-c", config.toString()), Map.of(), pasta).iniciar();
        if (formatar.processo.waitFor() != 0) {
            throw new IllegalStateException("format falhou: " + Files.readString(formatar.log));
        }
        return new Processo("kafka", java("-Xmx384m", "-cp", cp, "kafka.Kafka", config.toString()), Map.of(), pasta).iniciar();
    }

    static Processo connect(int portaKafka, int portaPg, Path pasta) throws IOException {
        Path infra = Path.of("..", "conector");
        Path worker = pasta.resolve("connect.properties");
        Files.writeString(worker, Files.readString(infra.resolve("connect.properties"))
                + "\nbootstrap.servers=localhost:" + portaKafka
                + "\noffset.storage.file.filename=" + pasta.resolve("connect.offsets").toString().replace('\\', '/')
                + "\nlisteners=http://localhost:" + portaLivre() + "\n");
        Path conector = pasta.resolve("outbox.properties");
        Files.writeString(conector, Files.readString(infra.resolve("outbox.properties"))
                + "\ndatabase.hostname=localhost\ndatabase.port=" + portaPg
                + "\ndatabase.user=postgres\ndatabase.password=\ndatabase.dbname=envios\n");
        return new Processo("connect", java("-Xmx384m", "-cp", infra.resolve(Path.of("target", "lib", "*")).toString(),
                "org.apache.kafka.connect.cli.ConnectStandalone", worker.toString(), conector.toString()), Map.of(), pasta).iniciar();
    }

    Processo iniciar() {
        ProcessBuilder b = new ProcessBuilder(comando).redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.appendTo(log.toFile()));
        b.environment().putAll(ambiente);
        try {
            processo = b.start();
        } catch (IOException e) {
            throw new IllegalStateException(nome, e);
        }
        return this;
    }

    /** SIGKILL: sem fechar conexões nem gravar nada. */
    void matar() {
        processo.destroyForcibly().onExit().join();
    }

    boolean vivo() {
        return processo.isAlive();
    }

    @Override
    public void close() {
        if (processo != null) {
            matar();
        }
    }

    static int portaLivre() throws IOException {
        try (ServerSocket s = new ServerSocket(0)) {
            return s.getLocalPort();
        }
    }

    private static List<String> java(String... argumentos) {
        List<String> c = new ArrayList<>(List.of(Path.of(System.getProperty("java.home"), "bin", "java").toString()));
        c.addAll(List.of(argumentos));
        return c;
    }
}
