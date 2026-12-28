package io.github.kenkanike.meteor.api.ai;

import java.util.ArrayList;
import java.util.List;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Builds a chat model for each provider that has a key. Both Gemini and Groq speak the OpenAI chat API, so one
 * Spring AI client covers both and keeps the image small enough for a free host.
 */
@Configuration
@EnableConfigurationProperties(AiProperties.class)
public class AiConfig {

    @Bean
    List<AiProvider> aiProviders(AiProperties properties) {
        List<AiProvider> providers = new ArrayList<>();
        add(providers, "gemini", properties.gemini(), properties);
        add(providers, "groq", properties.groq(), properties);
        return List.copyOf(providers);
    }

    private static void add(List<AiProvider> providers, String name, AiProperties.Provider p, AiProperties all) {
        if (!p.configured()) {
            return;
        }
        OpenAiChatOptions options = OpenAiChatOptions.builder()
                .baseUrl(p.baseUrl())
                .apiKey(p.apiKey())
                .model(p.model())
                .temperature(0.2)
                .timeout(all.timeout())
                .maxRetries(0)
                .build();
        providers.add(new AiProvider(name, p.model(), OpenAiChatModel.builder().options(options).build()));
    }
}
