package io.github.kenkanike.meteor.runner.connect;

import io.github.kenkanike.meteor.core.manifest.Ed25519Keys;
import io.github.kenkanike.meteor.core.manifest.ManifestVerifier;
import io.github.kenkanike.meteor.runner.engine.AutoStop;
import io.github.kenkanike.meteor.runner.engine.HeadlessRun;
import io.github.kenkanike.meteor.runner.engine.HostGuard;
import io.github.kenkanike.meteor.runner.metrics.MetricsCollector;
import java.io.IOException;
import java.io.PrintStream;
import java.time.Clock;
import java.time.Duration;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * Runs jobs from the hosted service, one at a time, until stopped.
 */
public class ConnectedRunner {

    private static final Duration MAX_BACKOFF = Duration.ofMinutes(2);

    private final ApiClient api;
    private final Function<UUID, MetricsTransport> transportFor;
    private MetricsTransport transport;
    private final boolean allowScripts;
    private final String version;
    private final PrintStream out;
    private final Clock clock;
    private volatile boolean stopping;

    public ConnectedRunner(ApiClient api, boolean allowScripts, String version, PrintStream out, Clock clock) {
        this(api, runnerId -> new HttpMetricsTransport(api), allowScripts, version, out, clock);
    }

    /**
     * Creates a runner with a chosen metrics transport.
     *
     * @param transportFor builds the transport once the runner knows its own id
     */
    public ConnectedRunner(ApiClient api, Function<UUID, MetricsTransport> transportFor, boolean allowScripts,
                           String version, PrintStream out, Clock clock) {
        this.api = api;
        this.transportFor = transportFor;
        this.allowScripts = allowScripts;
        this.version = version;
        this.out = out;
        this.clock = clock;
    }

    /**
     * Checks the token, then waits for and runs jobs until {@link #shutdown()} is called.
     *
     * @param maxJobs stop after this many jobs; use a negative number to keep going
     */
    public void run(int maxJobs) throws IOException, InterruptedException {
        UUID runnerId = api.whoami();
        transport = transportFor.apply(runnerId);
        JobPreparer preparer = new JobPreparer(
                new ManifestVerifier(Ed25519Keys.fromJwkX(api.manifestKey())), allowScripts, version, clock);
        out.println("Connected as runner " + runnerId + ". Waiting for runs...");
        int done = 0;
        Duration backoff = Duration.ofSeconds(2);
        while (!stopping && (maxJobs < 0 || done < maxJobs)) {
            try {
                Optional<ApiClient.Job> job = api.nextJob();
                if (job.isPresent()) {
                    execute(job.get(), preparer);
                    done++;
                }
                backoff = Duration.ofSeconds(2);
            } catch (IOException e) {
                out.println("Could not reach the api (" + e.getMessage() + "); retrying in " + backoff.toSeconds() + " s");
                Thread.sleep(backoff.toMillis());
                backoff = backoff.multipliedBy(2).compareTo(MAX_BACKOFF) > 0 ? MAX_BACKOFF : backoff.multipliedBy(2);
            }
        }
        transport.close();
    }

    void execute(ApiClient.Job job, JobPreparer preparer) throws IOException, InterruptedException {
        JobPreparer.Prepared prepared;
        try {
            prepared = preparer.prepare(job);
        } catch (RuntimeException e) {
            out.println("Refused run " + job.runId() + ": " + e.getMessage());
            api.reportStatus(job.runId(), "FAILED", e.getMessage());
            return;
        }
        out.println("Starting run " + job.runId() + " against " + String.join(", ", prepared.manifest().hosts()));
        MetricsSender sender = new MetricsSender(transport, job.runId());
        AutoStop autoStop = new AutoStop(prepared.manifest().caps(), sender);
        Object root = prepared.tree().getArray()[0];
        HeadlessRun[] holder = new HeadlessRun[1];
        Consumer<String> stopWith = reason -> {
            if (holder[0] != null) {
                holder[0].stop(reason);
            }
        };
        prepared.tree().add(root, new HostGuard(prepared.manifest().hosts(), stopWith));
        prepared.tree().add(root, new MetricsCollector(autoStop));
        HeadlessRun run = new HeadlessRun(prepared.tree());
        holder[0] = run;
        autoStop.attach(run);
        sender.onStopRequested(() -> run.stop("stopped from the web app"));

        if (api.reportStatus(job.runId(), "RUNNING", null)) {
            api.reportStatus(job.runId(), "FINISHED", "stopped before it started");
            return;
        }
        HeadlessRun.RunOutcome outcome = run.run();
        sender.flush();
        api.reportStatus(job.runId(), "FINISHED", outcome.stopReason());
        out.println("Finished run " + job.runId() + (outcome.stoppedEarly() ? " (" + outcome.stopReason() + ")" : ""));
    }

    public void shutdown() {
        stopping = true;
    }
}
