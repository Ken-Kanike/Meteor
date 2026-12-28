package io.github.kenkanike.meteor.core.jmeter;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import org.apache.jmeter.util.JMeterUtils;
import org.junit.jupiter.api.Test;

class JmeterEnvironmentTest {

    @Test
    void preparesAJmeterHomeOnceAndLoadsItsProperties() {
        Path home = JmeterEnvironment.ensureInitialized();

        assertThat(JmeterEnvironment.ensureInitialized()).isSameAs(home);
        assertThat(Files.exists(home.resolve("bin/saveservice.properties"))).isTrue();
        assertThat(JMeterUtils.getJMeterHome()).isEqualTo(home.toString());
        assertThat(JMeterUtils.getJMeterProperties()).isNotNull();
    }

    @Test
    void jmeterIsNeverAllowedToEndTheProcess() {
        JmeterEnvironment.ensureInitialized();

        assertThat(JMeterUtils.getPropDefault("jmeterengine.stopfail.system.exit", true)).isFalse();
        assertThat(JMeterUtils.getPropDefault("jmeterengine.force.system.exit", true)).isFalse();
        assertThat(JMeterUtils.getPropDefault("server.exitaftertest", true)).isFalse();
    }
}
