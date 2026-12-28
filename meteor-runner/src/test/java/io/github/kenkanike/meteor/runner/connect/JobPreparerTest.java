package io.github.kenkanike.meteor.runner.connect;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.kenkanike.meteor.core.jmeter.JmeterPlanConverter;
import io.github.kenkanike.meteor.core.jmeter.JmxFiles;
import io.github.kenkanike.meteor.core.manifest.ManifestVerifier;
import io.github.kenkanike.meteor.core.plan.PlanJson;
import java.time.Clock;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class JobPreparerTest {

    private StubApi api;
    private JobPreparer preparer;

    @BeforeEach
    void setUp() throws Exception {
        api = new StubApi();
        preparer = new JobPreparer(new ManifestVerifier(api.keys.getPublic()), false, "test", Clock.systemUTC());
    }

    @AfterEach
    void tearDown() {
        api.close();
    }

    @Test
    void preparesAPlanThatMatchesItsManifest() {
        ApiClient.Job job = api.job(UUID.randomUUID(), "PLAN", api.plan(2, 1), Set.of("127.0.0.1"));

        JobPreparer.Prepared prepared = preparer.prepare(job);

        assertThat(prepared.manifest().hosts()).containsExactly("127.0.0.1");
        assertThat(prepared.tree().list()).hasSize(1);
    }

    @Test
    void refusesContentThatWasChangedAfterSigning() {
        ApiClient.Job signed = api.job(UUID.randomUUID(), "PLAN", api.plan(2, 1), Set.of("127.0.0.1"));
        ApiClient.Job changed = new ApiClient.Job(signed.runId(), "PLAN", api.plan(400, 1), signed.manifest());

        assertThatThrownBy(() -> preparer.prepare(changed))
                .isInstanceOf(JobPreparer.JobRejectedException.class)
                .hasMessageContaining("does not match");
    }

    @Test
    void refusesAManifestForAnotherRun() {
        ApiClient.Job signed = api.job(UUID.randomUUID(), "PLAN", api.plan(2, 1), Set.of("127.0.0.1"));
        ApiClient.Job moved = new ApiClient.Job(UUID.randomUUID(), "PLAN", signed.content(), signed.manifest());

        assertThatThrownBy(() -> preparer.prepare(moved)).hasMessageContaining("another run");
    }

    @Test
    void refusesAManifestSignedByAnotherKey() throws Exception {
        try (StubApi other = new StubApi()) {
            ApiClient.Job job = other.job(UUID.randomUUID(), "PLAN", api.plan(2, 1), Set.of("127.0.0.1"));

            assertThatThrownBy(() -> preparer.prepare(job)).hasMessageContaining("not valid");
        }
    }

    @Test
    void refusesAPlanThatCallsHostsOutsideTheManifest() {
        ApiClient.Job job = api.job(UUID.randomUUID(), "PLAN", api.plan(2, 1), Set.of("example.com"));

        assertThatThrownBy(() -> preparer.prepare(job)).hasMessageContaining("127.0.0.1");
    }

    @Test
    void refusesAJmxFileThatCallsOtherHosts() {
        String jmx = JmxFiles.write(JmeterPlanConverter.toTestTree(PlanJson.read(api.plan(2, 1)), "ua"));
        ApiClient.Job job = api.job(UUID.randomUUID(), "JMX", jmx, Set.of("example.com"));

        assertThatThrownBy(() -> preparer.prepare(job)).hasMessageContaining("doesn't allow");
    }

    @Test
    void preparesAJmxFileWithinItsManifest() {
        String jmx = JmxFiles.write(JmeterPlanConverter.toTestTree(PlanJson.read(api.plan(2, 1)), "ua"));
        ApiClient.Job job = api.job(UUID.randomUUID(), "JMX", jmx, Set.of("127.0.0.1"));

        assertThat(preparer.prepare(job).tree().list()).hasSize(1);
    }
}
