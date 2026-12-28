package io.github.kenkanike.meteor.core.openapi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class OpenApiOutlineTest {

    static final String SPEC = """
            openapi: 3.0.3
            info:
              title: Shop API
            servers:
              - url: https://{env}.shop.example.com/v1
                variables:
                  env:
                    default: api
              - url: /relative-only
            paths:
              /orders:
                parameters:
                  - name: tenant
                    in: query
                    required: true
                get:
                  summary: List orders
                  parameters:
                    - name: page
                      in: query
                post:
                  operationId: createOrder
                  requestBody:
                    content:
                      application/json: {}
              /orders/{id}:
                get:
                  summary: |
                    Get one
                    order
            """;

    @Test
    void readsServersAndOperationsFromYaml() {
        OpenApiOutline outline = OpenApiOutline.parse(SPEC);

        assertThat(outline.title()).isEqualTo("Shop API");
        assertThat(outline.servers()).containsExactly("https://api.shop.example.com/v1");
        assertThat(outline.operations()).extracting(OpenApiOutline.Operation::method)
                .containsExactly("GET", "POST", "GET");
        assertThat(outline.operations().get(0).requiredQuery()).containsExactly("tenant");
        assertThat(outline.operations().get(1).summary()).isEqualTo("createOrder");
        assertThat(outline.operations().get(1).hasBody()).isTrue();
        assertThat(outline.operations().get(2).summary()).isEqualTo("Get one order");
        assertThat(outline.toPromptText()).contains("- GET /orders | List orders | required query: tenant")
                .contains("- POST /orders | createOrder | required query: tenant | takes a body");
    }

    @Test
    void readsSwagger2Json() {
        String spec = """
                {"swagger": "2.0", "host": "legacy.example.com", "basePath": "/api", "schemes": ["https"],
                 "paths": {"/ping": {"get": {"operationId": "ping"}}}}""";

        OpenApiOutline outline = OpenApiOutline.parse(spec);

        assertThat(outline.servers()).containsExactly("https://legacy.example.com/api");
        assertThat(outline.operations()).hasSize(1);
    }

    @Test
    void refusesTextThatIsNotASpec() {
        assertThatThrownBy(() -> OpenApiOutline.parse("hello: world")).hasMessageContaining("OpenAPI");
        assertThatThrownBy(() -> OpenApiOutline.parse("{not json")).hasMessageContaining("JSON or YAML");
        assertThatThrownBy(() -> OpenApiOutline.parse(" ")).hasMessageContaining("empty");
    }

    @Test
    void keepsAtMost80Operations() {
        StringBuilder spec = new StringBuilder("openapi: 3.1.0\ninfo: {title: Big}\npaths:\n");
        for (int i = 0; i < 100; i++) {
            spec.append("  /r").append(i).append(":\n    get: {summary: r").append(i).append("}\n");
        }

        OpenApiOutline outline = OpenApiOutline.parse(spec.toString());

        assertThat(outline.operations()).hasSize(OpenApiOutline.MAX_OPERATIONS);
        assertThat(outline.truncated()).isTrue();
        assertThat(outline.toPromptText()).contains("more operations were left out");
    }
}
