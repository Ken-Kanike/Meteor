package io.github.kenkanike.meteor.runner.engine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.kenkanike.meteor.core.jmeter.JmeterPlanConverter;
import io.github.kenkanike.meteor.core.plan.HttpMethod;
import io.github.kenkanike.meteor.core.plan.LoadProfile;
import io.github.kenkanike.meteor.core.plan.MeteorPlan;
import io.github.kenkanike.meteor.core.plan.Scenario;
import io.github.kenkanike.meteor.core.plan.Step;
import java.net.URI;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.apache.jorphan.collections.ListedHashTree;
import org.junit.jupiter.api.Test;

class HeadlessRunTest {

    static MeteorPlan plan(String url, int users, int holdSeconds) {
        Step step = new Step("Ping", HttpMethod.GET, URI.create(url), Map.of(), null, 50);
        return new MeteorPlan("Local", List.of(new Scenario("Ping", 1, List.of(step))),
                new LoadProfile(users, 0, holdSeconds), List.of());
    }

    @Test
    void runsAPlanAgainstALocalServerAndSendsMeteorsUserAgent() throws Exception {
        try (LocalTarget target = new LocalTarget()) {
            HeadlessRun run = new HeadlessRun(
                    JmeterPlanConverter.toTestTree(plan(target.url("/ok"), 2, 2), "Meteor/test (run 1)"));

            HeadlessRun.RunOutcome outcome = run.run();

            assertThat(target.hits()).isGreaterThan(5);
            assertThat(target.userAgentHits()).isEqualTo(target.hits());
            assertThat(outcome.stoppedEarly()).isFalse();
            assertThat(outcome.duration()).isGreaterThanOrEqualTo(Duration.ofMillis(1500));
        }
    }

    @Test
    void stopEndsTheRunEarlyWithItsReason() throws Exception {
        try (LocalTarget target = new LocalTarget()) {
            HeadlessRun run = new HeadlessRun(
                    JmeterPlanConverter.toTestTree(plan(target.url("/ok"), 1, 60), "Meteor/test (run 2)"));
            Thread stopper = Thread.ofVirtual().start(() -> {
                try {
                    Thread.sleep(1000);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                run.stop("stopped by test");
            });

            HeadlessRun.RunOutcome outcome = run.run();
            stopper.join();

            assertThat(outcome.stoppedEarly()).isTrue();
            assertThat(outcome.stopReason()).isEqualTo("stopped by test");
            assertThat(outcome.duration()).isLessThan(Duration.ofSeconds(30));
        }
    }

    @Test
    void refusesAnEmptyTreeAndASecondStart() throws Exception {
        assertThatThrownBy(() -> new HeadlessRun(new ListedHashTree())).isInstanceOf(IllegalArgumentException.class);

        try (LocalTarget target = new LocalTarget()) {
            HeadlessRun run = new HeadlessRun(
                    JmeterPlanConverter.toTestTree(plan(target.url("/ok"), 1, 1), "Meteor/test (run 3)"));
            run.run();
            assertThatThrownBy(run::run).isInstanceOf(IllegalStateException.class);
        }
    }
}
