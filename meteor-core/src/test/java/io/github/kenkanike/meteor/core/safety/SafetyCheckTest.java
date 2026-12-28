package io.github.kenkanike.meteor.core.safety;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.kenkanike.meteor.core.plan.HttpMethod;
import io.github.kenkanike.meteor.core.plan.LoadProfile;
import io.github.kenkanike.meteor.core.plan.MeteorPlan;
import io.github.kenkanike.meteor.core.plan.Scenario;
import io.github.kenkanike.meteor.core.plan.Step;
import java.net.URI;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class SafetyCheckTest {

    private static MeteorPlan plan(int users, int rampUp, int hold, String... urls) {
        List<Step> steps = java.util.Arrays.stream(urls)
                .map(u -> new Step(u, HttpMethod.GET, URI.create(u), Map.of(), null, 0))
                .toList();
        return new MeteorPlan("p", List.of(new Scenario("s", 1, steps)), new LoadProfile(users, rampUp, hold), null);
    }

    @Test
    void passesAPlanThatOnlyCallsVerifiedHostsWithinTheCaps() {
        MeteorPlan plan = plan(100, 60, 300, "https://api.example.com/a", "https://API.example.com/b");

        assertThat(SafetyCheck.check(plan, Set.of("api.example.com"), RunCaps.HOSTED)).isEmpty();
    }

    @Test
    void flagsEveryUnverifiedHost() {
        MeteorPlan plan = plan(1, 0, 1, "https://api.example.com/", "https://other.example.org/");

        assertThat(SafetyCheck.check(plan, Set.of("api.example.com"), RunCaps.HOSTED))
                .extracting(Violation::kind)
                .containsExactly(Violation.Kind.UNVERIFIED_HOST);
    }

    @Test
    void verifyingAHostDoesNotCoverItsSubdomainsOrParent() {
        Set<String> verified = Set.of("example.com");

        assertThat(SafetyCheck.isAllowedHost("example.com", verified)).isTrue();
        assertThat(SafetyCheck.isAllowedHost("EXAMPLE.com", verified)).isTrue();
        assertThat(SafetyCheck.isAllowedHost("api.example.com", verified)).isFalse();
        assertThat(SafetyCheck.isAllowedHost("com", verified)).isFalse();
        assertThat(SafetyCheck.isAllowedHost(null, verified)).isFalse();
    }

    @Test
    void flagsTooManyUsersAndTooLongARun() {
        MeteorPlan plan = plan(501, 600, 1201, "https://api.example.com/");

        assertThat(SafetyCheck.check(plan, Set.of("api.example.com"), RunCaps.HOSTED))
                .extracting(Violation::kind)
                .containsExactly(Violation.Kind.TOO_MANY_USERS, Violation.Kind.TOO_LONG);
    }

    @Test
    void clampLowersLoadToFitTheCaps() {
        MeteorPlan clamped = SafetyCheck.clamp(plan(2000, 600, 3600, "https://api.example.com/"), RunCaps.HOSTED);

        assertThat(clamped.load()).isEqualTo(new LoadProfile(500, 600, 1200));
        assertThat(SafetyCheck.check(clamped, Set.of("api.example.com"), RunCaps.HOSTED)).isEmpty();
    }

    @Test
    void clampKeepsAPlanThatAlreadyFits() {
        MeteorPlan plan = plan(10, 5, 60, "https://api.example.com/");

        assertThat(SafetyCheck.clamp(plan, RunCaps.HOSTED)).isSameAs(plan);
    }
}
