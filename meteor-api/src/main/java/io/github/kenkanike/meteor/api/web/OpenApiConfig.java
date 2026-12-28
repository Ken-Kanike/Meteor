package io.github.kenkanike.meteor.api.web;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.License;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springdoc.core.models.GroupedOpenApi;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Describes the api as an OpenAPI 3 document at {@code /v3/api-docs}, with a browsable UI at {@code /swagger-ui.html}.
 */
@Configuration
public class OpenApiConfig {

    @Bean
    OpenAPI meteorOpenApi(@Value("${meteor.version:dev}") String version) {
        return new OpenAPI()
                .info(new Info()
                        .title("Meteor API")
                        .version(version)
                        .description("Plans, ownership checks, runs, live results and AI reports for Meteor, "
                                + "the free load-testing runner for Apache JMeter.")
                        .license(new License().name("MIT").url("https://opensource.org/licenses/MIT")))
                .components(new Components()
                        .addSecuritySchemes("session", new SecurityScheme()
                                .type(SecurityScheme.Type.APIKEY)
                                .in(SecurityScheme.In.COOKIE)
                                .name("JSESSIONID")
                                .description("Session cookie set after GitHub sign-in"))
                        .addSecuritySchemes("runnerToken", new SecurityScheme()
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .description("Runner pairing token, starting with mtr_")))
                .addSecurityItem(new SecurityRequirement().addList("session"));
    }

    @Bean
    GroupedOpenApi webApi() {
        return GroupedOpenApi.builder().group("web").pathsToMatch("/api/v1/**")
                .pathsToExclude("/api/v1/runner/**").build();
    }

    @Bean
    GroupedOpenApi runnerApi() {
        return GroupedOpenApi.builder().group("runner").pathsToMatch("/api/v1/runner/**")
                .addOpenApiCustomizer(api -> api.getPaths().values().forEach(path -> path.readOperations()
                        .forEach(op -> op.setSecurity(java.util.List.of(new SecurityRequirement().addList("runnerToken"))))))
                .build();
    }
}
