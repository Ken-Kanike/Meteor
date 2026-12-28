package io.github.kenkanike.meteor.core.plan;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/**
 * A Meteor load test: who does what, how many of them, and what counts as a pass.
 *
 * <p>This is the format the AI drafts and the web app edits. The runner converts it into a JMeter test.
 *
 * @param name plan name
 * @param scenarios user journeys
 * @param load load shape
 * @param criteria pass rules, may be empty
 */
public record MeteorPlan(String name, List<Scenario> scenarios, LoadProfile load, List<PassCriterion> criteria) {

    /** Current version of the plan format. */
    public static final int FORMAT_VERSION = 1;

    public MeteorPlan {
        if (name == null || name.isBlank()) {
            throw new PlanValidationException("plan name must not be blank");
        }
        if (scenarios == null || scenarios.isEmpty()) {
            throw new PlanValidationException("plan needs at least one scenario");
        }
        if (load == null) {
            throw new PlanValidationException("plan needs a load profile");
        }
        Set<String> names = new HashSet<>();
        for (Scenario scenario : scenarios) {
            if (!names.add(scenario.name())) {
                throw new PlanValidationException("scenario names must be unique: '" + scenario.name() + "'");
            }
        }
        scenarios = List.copyOf(scenarios);
        criteria = criteria == null ? List.of() : List.copyOf(criteria);
    }

    /**
     * Every host the plan sends requests to, sorted.
     *
     * @return lower-case host names
     */
    public Set<String> hosts() {
        Set<String> hosts = new TreeSet<>();
        scenarios.forEach(s -> s.steps().forEach(step -> hosts.add(step.host())));
        return Set.copyOf(hosts);
    }
}
