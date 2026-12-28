package io.github.kenkanike.meteor.runner.engine;

import java.net.URL;
import java.util.Locale;
import java.util.Set;
import java.util.function.Consumer;
import org.apache.jmeter.engine.util.NoThreadClone;
import org.apache.jmeter.processor.PreProcessor;
import org.apache.jmeter.protocol.http.sampler.HTTPSamplerBase;
import org.apache.jmeter.samplers.Sampler;
import org.apache.jmeter.testelement.AbstractTestElement;
import org.apache.jmeter.threads.JMeterContextService;

/**
 * Checks every HTTP request just before it is sent and blocks any that would leave the allowed hosts.
 *
 * <p>JMeter can build a URL at run time from variables or a full URL in the path, so the host is checked on the
 * final URL. A blocked request is pointed at {@code blocked.invalid}, a name that by standard never resolves, and the
 * run is stopped with the reason.
 */
public class HostGuard extends AbstractTestElement implements PreProcessor, NoThreadClone {

    /** Host that blocked requests are sent to instead. It never resolves. */
    public static final String BLOCKED_HOST = "blocked.invalid";

    private final transient Set<String> allowed;
    private final transient Consumer<String> onBlocked;

    public HostGuard(Set<String> allowedHosts, Consumer<String> onBlocked) {
        this.allowed = allowedHosts.stream().map(h -> h.toLowerCase(Locale.ROOT)).collect(java.util.stream.Collectors.toUnmodifiableSet());
        this.onBlocked = onBlocked;
        setName("Meteor host guard");
    }

    @Override
    public void process() {
        Sampler sampler = JMeterContextService.getContext().getCurrentSampler();
        if (sampler instanceof HTTPSamplerBase http) {
            check(http);
        }
    }

    void check(HTTPSamplerBase http) {
        String host;
        try {
            URL url = http.getUrl();
            host = url.getHost().toLowerCase(Locale.ROOT);
        } catch (Exception e) {
            host = String.valueOf(http.getDomain()).toLowerCase(Locale.ROOT);
        }
        if (!allowed.contains(host)) {
            http.setProtocol("http");
            http.setDomain(BLOCKED_HOST);
            http.setPort(80);
            http.setPath("/");
            onBlocked.accept("stopped: a request tried to reach " + host + ", which this run may not test");
        }
    }
}
