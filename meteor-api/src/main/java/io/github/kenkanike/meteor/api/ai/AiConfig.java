package io.github.kenkanike.meteor.api.ai;

import java.util.ArrayList;
import java.util.List;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Lists the AI providers in the order they are tried. They all speak the OpenAI chat API, so one Spring
 * AI client covers them and keeps the image small enough for a free host.
 */
@Configuration
@EnableConfigurationProperties(AiProperties.class)
public class AiConfig {

    @Bean
    List<AiProvider> aiProviders(AiProperties properties) {
        List<AiProvider> providers = new ArrayList<>();
        for (AiVendor vendor : AiVendor.values()) {
            AiProperties.Provider p = properties.provider(vendor);
            if (p != null && p.configured()) {
                providers.add(new AiProvider(vendor, p.model(), p.baseUrl()));
            }
        }
        return List.copyOf(providers);
    }
}
