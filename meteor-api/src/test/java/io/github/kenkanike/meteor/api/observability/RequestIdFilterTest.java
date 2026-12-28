package io.github.kenkanike.meteor.api.observability;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class RequestIdFilterTest {

    private final RequestIdFilter filter = new RequestIdFilter();

    private String[] run(String incoming) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/me");
        if (incoming != null) {
            request.addHeader(RequestIdFilter.HEADER, incoming);
        }
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicReference<String> seen = new AtomicReference<>();
        filter.doFilter(request, response, (req, res) -> seen.set(MDC.get(RequestIdFilter.MDC_KEY)));
        return new String[] {seen.get(), response.getHeader(RequestIdFilter.HEADER), MDC.get(RequestIdFilter.MDC_KEY)};
    }

    @Test
    void keepsASafeIncomingIdForLogsAndTheResponse() throws Exception {
        String[] out = run("gateway-1234");

        assertThat(out[0]).isEqualTo("gateway-1234");
        assertThat(out[1]).isEqualTo("gateway-1234");
        assertThat(out[2]).isNull();
    }

    @Test
    void replacesAMissingOrUnsafeId() throws Exception {
        assertThat(run(null)[1]).hasSize(36);
        assertThat(run("bad\nid injected into logs")[1]).doesNotContain("\n").hasSize(36);
    }
}
