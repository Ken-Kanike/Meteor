package io.github.kenkanike.meteor.core.safety;

import io.github.kenkanike.meteor.core.plan.LoadProfile;
import io.github.kenkanike.meteor.core.plan.MeteorPlan;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Checks a plan against the verified hosts and the run caps.
 *
 * <p>The api runs this before it signs a job, and the runner runs it again before it sends a request.
 */
public final class SafetyCheck {

    private SafetyCheck() {
    }

    /**
     * Lists every rule the plan breaks.
     *
     * @param plan the plan
     * @param verifiedHosts hosts the user has proved they own
     * @param caps limits for this run
     * @return violations, empty when the plan may run
     */
    public static List<Violation> check(MeteorPlan plan, Set<String> verifiedHosts, RunCaps caps) {
        Set<String> allowed = normalise(verifiedHosts);
        List<Violation> violations = new ArrayList<>();
        for (String host : plan.hosts()) {
            if (!allowed.contains(host)) {
                violations.add(new Violation(Violation.Kind.UNVERIFIED_HOST,
                        host + " is not verified; prove you own it before testing it"));
            }
        }
        LoadProfile load = plan.load();
        if (load.users() > caps.maxUsers()) {
            violations.add(new Violation(Violation.Kind.TOO_MANY_USERS,
                    load.users() + " users is above the limit of " + caps.maxUsers()));
        }
        if (load.totalSeconds() > caps.maxDurationSeconds()) {
            violations.add(new Violation(Violation.Kind.TOO_LONG,
                    load.totalSeconds() + " seconds is above the limit of " + caps.maxDurationSeconds()));
        }
        return List.copyOf(violations);
    }

    /**
     * Whether a request to this host is allowed. Matching is exact: verifying a host does not cover its subdomains.
     *
     * @param host request host
     * @param verifiedHosts hosts the user has proved they own
     * @return true when the host is on the list
     */
    public static boolean isAllowedHost(String host, Set<String> verifiedHosts) {
        return host != null && normalise(verifiedHosts).contains(host.toLowerCase(Locale.ROOT));
    }

    /**
     * Returns a copy of the plan with users and duration lowered to fit the caps. Hosts are not changed.
     *
     * @param plan the plan
     * @param caps limits for this run
     * @return a plan that fits the caps
     */
    public static MeteorPlan clamp(MeteorPlan plan, RunCaps caps) {
        LoadProfile load = plan.load();
        int users = Math.min(load.users(), caps.maxUsers());
        int rampUp = Math.min(load.rampUpSeconds(), caps.maxDurationSeconds() - 1);
        int hold = Math.max(1, Math.min(load.holdSeconds(), caps.maxDurationSeconds() - rampUp));
        LoadProfile clamped = new LoadProfile(users, rampUp, hold);
        return clamped.equals(load) ? plan : new MeteorPlan(plan.name(), plan.scenarios(), clamped, plan.criteria());
    }

    private static Set<String> normalise(Set<String> hosts) {
        return hosts == null ? Set.of() : hosts.stream()
                .map(h -> h.toLowerCase(Locale.ROOT))
                .collect(Collectors.toUnmodifiableSet());
    }
}
