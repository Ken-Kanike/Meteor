package io.github.kenkanike.meteor.core.jmeter;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.kenkanike.meteor.core.plan.PlanJson;
import org.junit.jupiter.api.Test;

class JmxOutlineTest {

    @Test
    void outlinesThreadGroupsSamplersAndTimersWithoutRunningAnything() {
        String plan = """
                {"name": "Shop", "load": {"users": 20, "rampUpSeconds": 10, "holdSeconds": 60},
                 "scenarios": [{"name": "browse", "weight": 1, "steps": [
                   {"name": "Home", "method": "GET", "url": "https://shop.example.com/", "thinkTimeMs": 500}]}]}
                """;
        String jmx = JmxFiles.write(JmeterPlanConverter.toTestTree(PlanJson.read(plan), "Meteor/test"));

        String outline = JmxOutline.of(jmx);

        assertThat(outline).contains("- TestPlan").contains("- ThreadGroup \"browse\"").contains("num_threads=20")
                .contains("ramp_time=10").contains("- HTTPSamplerProxy \"Home\"").contains("domain=shop.example.com")
                .contains("method=GET").contains("- ConstantTimer").contains("delay=500");
        assertThat(outline.lines()).anyMatch(l -> l.startsWith("    - HTTPSamplerProxy"));
    }

    @Test
    void marksDisabledElementsAndLeavesScriptTextOut() {
        String jmx = """
                <?xml version="1.0" encoding="UTF-8"?>
                <jmeterTestPlan version="1.2"><hashTree>
                  <TestPlan testclass="TestPlan" testname="Legacy"/>
                  <hashTree>
                    <JSR223Sampler testclass="JSR223Sampler" testname="Setup" enabled="false">
                      <stringProp name="script">System.exit(1)</stringProp>
                    </JSR223Sampler>
                    <hashTree/>
                  </hashTree>
                </hashTree></jmeterTestPlan>""";

        String outline = JmxOutline.of(jmx);

        assertThat(outline).contains("- JSR223Sampler \"Setup\" (disabled)").doesNotContain("System.exit");
    }
}
