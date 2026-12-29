package io.github.kenkanike.meteor.api.ai;

import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/** Makes service calls in a test behave as if the web app had sent a person's AI key with the request. */
public final class TestAiKeys {

    /** A stand-in Gemini key; the fake AI server accepts anything. */
    public static final String GEMINI = "fake-gemini-key-for-tests";

    private TestAiKeys() {
    }

    public static void sendGeminiKey() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader(RequestAiKeys.HEADERS.get("gemini"), GEMINI);
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
    }

    public static void clear() {
        RequestContextHolder.resetRequestAttributes();
    }
}
