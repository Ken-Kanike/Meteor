package io.github.kenkanike.meteor.runner.cli;

import io.github.kenkanike.meteor.runner.connect.ApiClient;
import io.github.kenkanike.meteor.runner.connect.ConnectedRunner;
import io.github.kenkanike.meteor.runner.connect.HttpMetricsTransport;
import io.github.kenkanike.meteor.runner.connect.KafkaMetricsTransport;
import io.github.kenkanike.meteor.runner.connect.MetricsTransport;
import java.io.IOException;
import java.io.PrintStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.util.List;
import java.util.UUID;
import java.util.function.Function;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.ExitCodeGenerator;
import org.springframework.stereotype.Component;

/**
 * The runner's command line.
 *
 * <pre>
 * meteor-runner run --plan=checkout.json --confirm-ownership
 * meteor-runner run --plan=legacy.jmx --confirm-ownership --allow-scripts
 * </pre>
 */
@Component
public class RunnerCommand implements ApplicationRunner, ExitCodeGenerator {

    static final String USAGE = """
            Meteor runner

            Usage:
              meteor-runner run --plan=<file.json|file.jmx> --confirm-ownership [--allow-scripts]
              meteor-runner connect --api=<https://...> [--token-file=<file>] [--allow-scripts]
                                    [--private-network] [--metrics=kafka --kafka-bootstrap=<host:port>]

            The connect command reads the pairing token from the METEOR_RUNNER_TOKEN environment
            variable, or from --token-file, and runs jobs started in the web app.

            Options:
              --plan               Meteor plan (.json) or JMeter test (.jmx) to run
              --confirm-ownership  Confirm you own, or have permission to test, every host in the plan
              --allow-scripts      Allow script elements (JSR223, BeanShell, OS Process) in a .jmx file
              --api                Address of the Meteor api
              --token-file         File holding the pairing token
              --private-network    Allow a plain http api address, for Docker Compose or a cluster network
              --metrics            How results reach the api: http (default) or kafka
              --kafka-bootstrap    Kafka servers for --metrics=kafka, such as kafka:9092
            """;

    private final PrintStream out;
    private final String version;
    private int exitCode;

    @Autowired
    public RunnerCommand(@Value("${meteor.version:dev}") String version) {
        this(System.out, version);
    }

    RunnerCommand(PrintStream out, String version) {
        this.out = out;
        this.version = version;
    }

    @Override
    public void run(ApplicationArguments args) {
        List<String> words = args.getNonOptionArgs();
        if (!words.isEmpty() && words.get(0).equals("connect")) {
            exitCode = connect(args);
            return;
        }
        if (words.isEmpty() || !words.get(0).equals("run")) {
            out.print(USAGE);
            boolean askedForHelp = words.isEmpty() || args.containsOption("help");
            exitCode = askedForHelp ? 0 : OfflineRun.NOT_STARTED;
            return;
        }
        try {
            exitCode = new OfflineRun(out, version).execute(RunOptions.from(args));
        } catch (IllegalArgumentException e) {
            out.println(e.getMessage());
            out.print(USAGE);
            exitCode = OfflineRun.NOT_STARTED;
        }
    }

    private int connect(ApplicationArguments args) {
        List<String> api = args.getOptionValues("api");
        if (api == null || api.isEmpty()) {
            out.println("--api=<address> is required");
            return OfflineRun.NOT_STARTED;
        }
        try {
            String token = readToken(args);
            ApiClient client = new ApiClient(URI.create(api.get(0)), token, version,
                    args.containsOption("private-network"));
            Function<UUID, MetricsTransport> transport = transportFor(args, client);
            ConnectedRunner runner = new ConnectedRunner(client, transport,
                    args.containsOption("allow-scripts"), version, out, Clock.systemUTC());
            Runtime.getRuntime().addShutdownHook(new Thread(runner::shutdown));
            runner.run(-1);
            return 0;
        } catch (IllegalArgumentException | IOException e) {
            out.println(e.getMessage());
            return OfflineRun.NOT_STARTED;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return 0;
        }
    }

    private static Function<UUID, MetricsTransport> transportFor(ApplicationArguments args, ApiClient client) {
        List<String> metrics = args.getOptionValues("metrics");
        String kind = metrics == null || metrics.isEmpty() ? "http" : metrics.get(0);
        return switch (kind) {
            case "http" -> runnerId -> new HttpMetricsTransport(client);
            case "kafka" -> {
                List<String> bootstrap = args.getOptionValues("kafka-bootstrap");
                if (bootstrap == null || bootstrap.isEmpty()) {
                    throw new IllegalArgumentException("--metrics=kafka needs --kafka-bootstrap=<host:port>");
                }
                yield runnerId -> new KafkaMetricsTransport(bootstrap.get(0), runnerId, client);
            }
            default -> throw new IllegalArgumentException("--metrics must be http or kafka");
        };
    }

    private static String readToken(ApplicationArguments args) throws IOException {
        List<String> file = args.getOptionValues("token-file");
        String token = file != null && !file.isEmpty()
                ? Files.readString(Path.of(file.get(0)), StandardCharsets.UTF_8).strip()
                : System.getenv("METEOR_RUNNER_TOKEN");
        if (token == null || token.isBlank()) {
            throw new IllegalArgumentException("set METEOR_RUNNER_TOKEN or pass --token-file with the pairing token");
        }
        return token;
    }

    @Override
    public int getExitCode() {
        return exitCode;
    }
}
