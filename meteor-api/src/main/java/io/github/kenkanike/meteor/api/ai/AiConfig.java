package io.github.kenkanike.meteor.api.ai;

import java.util.ArrayList;
import java.util.List;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Lists the AI providers in the order they are tried. Both Gemini and Groq speak the OpenAI chat API, so one Spring
 * AI client covers both and keeps the image small enough for a free host.
 */
@Configuration
@EnableConfigurationProperties(AiProperties.class)
public class AiConfig {

    @Bean
    List<AiProvider> aiProviders(AiProperties properties) {
        List<AiProvider> providers = new ArrayList<>();
        add(providers, "gemini", properties.gemini());
        add(providers, "groq", properties.groq());
        return List.copyOf(providers);
    }

    private static void add(List<AiProvider> providers, String name, AiProperties.Provider p) {
        if (p.configured()) {
            providers.add(new AiProvider(name, p.model(), p.baseUrl()));
        }
    }
}
