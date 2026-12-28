package io.github.kenkanike.meteor.runner.engine;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.kenkanike.meteor.core.jmeter.JmeterEnvironment;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.apache.jmeter.protocol.http.sampler.HTTPSamplerProxy;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class HostGuardTest {

    @BeforeAll
    static void init() {
        JmeterEnvironment.ensureInitialized();
    }

    @Test
    void letsAllowedHostsThrough() {
        List<String> stops = new ArrayList<>();
        HTTPSamplerProxy sampler = sampler("https", "api.example.com", "/orders");

        new HostGuard(Set.of("api.example.com"), stops::add).check(sampler);

        assertThat(stops).isEmpty();
        assertThat(sampler.getDomain()).isEqualTo("api.example.com");
    }

    @Test
    void redirectsOtherHostsToANameThatNeverResolvesAndStops() {
        List<String> stops = new ArrayList<>();
        HTTPSamplerProxy sampler = sampler("https", "victim.example.org", "/");

        new HostGuard(Set.of("api.example.com"), stops::add).check(sampler);

        assertThat(sampler.getDomain()).isEqualTo(HostGuard.BLOCKED_HOST);
        assertThat(stops).singleElement().asString().contains("victim.example.org");
    }

    @Test
    void checksAFullUrlWrittenIntoThePath() {
        List<String> stops = new ArrayList<>();
        HTTPSamplerProxy sampler = sampler("https", "api.example.com", "https://victim.example.org/x");

        new HostGuard(Set.of("api.example.com"), stops::add).check(sampler);

        assertThat(stops).hasSize(1);
    }

    private static HTTPSamplerProxy sampler(String protocol, String host, String path) {
        HTTPSamplerProxy sampler = new HTTPSamplerProxy();
        sampler.setProtocol(protocol);
        sampler.setDomain(host);
        sampler.setPath(path);
        sampler.setMethod("GET");
        return sampler;
    }
}
