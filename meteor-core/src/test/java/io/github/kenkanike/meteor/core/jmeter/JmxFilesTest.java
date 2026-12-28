package io.github.kenkanike.meteor.core.jmeter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.kenkanike.meteor.core.plan.HttpMethod;
import io.github.kenkanike.meteor.core.plan.LoadProfile;
import io.github.kenkanike.meteor.core.plan.MeteorPlan;
import io.github.kenkanike.meteor.core.plan.Scenario;
import io.github.kenkanike.meteor.core.plan.Step;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import org.apache.jmeter.protocol.http.sampler.HTTPSamplerProxy;
import org.apache.jmeter.testelement.TestPlan;
import org.apache.jmeter.threads.ThreadGroup;
import org.apache.jorphan.collections.HashTree;
import org.junit.jupiter.api.Test;

class JmxFilesTest {

    private static String resource(String path) throws IOException {
        try (InputStream in = JmxFilesTest.class.getResourceAsStream(path)) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static MeteorPlan plan() {
        Step home = new Step("Home", HttpMethod.GET, URI.create("https://www.example.com/"), Map.of(), null, 500);
        return new MeteorPlan("Smoke", List.of(new Scenario("Visit", 1, List.of(home))),
                new LoadProfile(5, 10, 30), List.of());
    }

    @Test
    void writesAPlanThatJmeterLoadsBack() {
        String xml = JmxFiles.write(JmeterPlanConverter.toTestTree(plan(), "Meteor/0.1.0 (run 1)"));

        assertThat(xml).contains("<jmeterTestPlan").contains("www.example.com");

        HashTree tree = JmxFiles.load(xml, false);
        Object root = tree.getArray()[0];
        assertThat(root).isInstanceOf(TestPlan.class);
        HashTree planTree = tree.getTree(root);
        ThreadGroup group = (ThreadGroup) planTree.getArray()[0];
        assertThat(group.getNumThreads()).isEqualTo(5);
        HTTPSamplerProxy sampler = (HTTPSamplerProxy) planTree.getTree(group).getArray()[0];
        assertThat(sampler.getDomain()).isEqualTo("www.example.com");
    }

    @Test
    void inspectionOfAMeteorExportFindsNothingToBlock() {
        JmxReport report = JmxFiles.inspect(JmxFiles.write(JmeterPlanConverter.toTestTree(plan(), "Meteor")));

        assertThat(report.hosts()).containsExactly("www.example.com");
        assertThat(report.findings()).isEmpty();
        assertThat(report.runsScripts()).isFalse();
    }

    @Test
    void flagsScriptsFunctionsAndDynamicHosts() throws IOException {
        JmxReport report = JmxFiles.inspect(resource("/jmx/scripted.jmx"));

        assertThat(report.hosts()).containsExactly("api.example.com");
        assertThat(report.runsScripts()).isTrue();
        assertThat(report.findings()).extracting(JmxFinding::kind).containsExactlyInAnyOrder(
                JmxFinding.Kind.SCRIPT_ELEMENT, JmxFinding.Kind.SCRIPT_ELEMENT,
                JmxFinding.Kind.DYNAMIC_HOST, JmxFinding.Kind.SCRIPT_FUNCTION);
        assertThat(report.findings()).extracting(JmxFinding::element)
                .contains("Setup script", "Shell", "${tenant}.example.com", "__groovy");
    }

    @Test
    void refusesToLoadScriptsWithoutPermission() throws IOException {
        String xml = resource("/jmx/scripted.jmx");

        assertThatThrownBy(() -> JmxFiles.load(xml, false))
                .isInstanceOf(JmxRejectedException.class)
                .hasMessageContaining("runs scripts");
    }

    @Test
    void rejectsDoctypeSoExternalEntitiesCanNotLeakFiles() throws IOException {
        String xml = resource("/jmx/doctype.jmx");

        assertThatThrownBy(() -> JmxFiles.inspect(xml))
                .isInstanceOf(JmxRejectedException.class)
                .hasMessageContaining("DOCTYPE");
    }

    @Test
    void rejectsEmptyOversizedAndForeignFiles() {
        assertThatThrownBy(() -> JmxFiles.inspect("")).isInstanceOf(JmxRejectedException.class);
        assertThatThrownBy(() -> JmxFiles.inspect("<jmeterTestPlan>" + "x".repeat(JmxFiles.MAX_BYTES)))
                .hasMessageContaining("5 MB");
        assertThatThrownBy(() -> JmxFiles.inspect("<project/>")).hasMessageContaining("not a JMeter test plan");
    }
}
