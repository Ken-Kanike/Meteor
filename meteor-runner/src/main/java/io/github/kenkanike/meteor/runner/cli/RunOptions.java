package io.github.kenkanike.meteor.runner.cli;

import java.nio.file.Path;
import java.util.List;
import org.springframework.boot.ApplicationArguments;

/**
 * Options for {@code meteor-runner run}.
 *
 * @param planFile a Meteor plan ({@code .json}) or JMeter test ({@code .jmx})
 * @param confirmOwnership the user confirms they own or may test every host
 * @param allowScripts the user allows script elements in a {@code .jmx} file
 */
public record RunOptions(Path planFile, boolean confirmOwnership, boolean allowScripts) {

    /**
     * Reads options from the command line.
     *
     * @param args parsed arguments
     * @return the options
     * @throws IllegalArgumentException when {@code --plan} is missing
     */
    public static RunOptions from(ApplicationArguments args) {
        List<String> plan = args.getOptionValues("plan");
        if (plan == null || plan.isEmpty() || plan.get(0).isBlank()) {
            throw new IllegalArgumentException("--plan=<file> is required");
        }
        return new RunOptions(Path.of(plan.get(0)), args.containsOption("confirm-ownership"),
                args.containsOption("allow-scripts"));
    }
}
