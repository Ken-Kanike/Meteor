package io.github.kenkanike.meteor.runner.cli;

import java.io.PrintStream;
import java.util.List;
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

            Options:
              --plan               Meteor plan (.json) or JMeter test (.jmx) to run
              --confirm-ownership  Confirm you own, or have permission to test, every host in the plan
              --allow-scripts      Allow script elements (JSR223, BeanShell, OS Process) in a .jmx file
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

    @Override
    public int getExitCode() {
        return exitCode;
    }
}
