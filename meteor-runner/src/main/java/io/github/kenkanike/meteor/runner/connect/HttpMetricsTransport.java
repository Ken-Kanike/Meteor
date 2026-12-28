package io.github.kenkanike.meteor.runner.connect;

import io.github.kenkanike.meteor.core.metrics.SecondMetrics;
import java.io.IOException;
import java.util.List;
import java.util.UUID;

/**
 * Posts rows to the api over HTTPS. The reply carries the stop flag, so no extra call is needed.
 */
public class HttpMetricsTransport implements MetricsTransport {

    private final ApiClient api;

    public HttpMetricsTransport(ApiClient api) {
        this.api = api;
    }

    @Override
    public boolean send(UUID runId, List<SecondMetrics> rows) throws IOException, InterruptedException {
        return api.sendMetrics(runId, rows);
    }
}
