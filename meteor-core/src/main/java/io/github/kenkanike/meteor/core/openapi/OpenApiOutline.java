package io.github.kenkanike.meteor.core.openapi;

import java.net.URI;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.dataformat.yaml.YAMLMapper;

/**
 * A short outline of an OpenAPI or Swagger document: its servers and operations, and nothing else.
 *
 * <p>The AI sees this outline instead of the whole spec. It is smaller, so it fits free-tier token limits, and it
 * leaves out examples and descriptions, which is where secrets and noise tend to live.
 *
 * @param title the API's title
 * @param servers absolute server URLs from the spec
 * @param operations up to {@link #MAX_OPERATIONS} operations
 * @param truncated whether operations were left out
 */
public record OpenApiOutline(String title, List<String> servers, List<Operation> operations, boolean truncated) {

    /** Largest spec accepted, in characters. */
    public static final int MAX_SPEC_CHARS = 512 * 1024;
    /** Most operations kept in an outline. */
    public static final int MAX_OPERATIONS = 80;

    private static final Set<String> METHODS = Set.of("get", "post", "put", "patch", "delete", "head", "options");
    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final YAMLMapper YAML = YAMLMapper.builder().build();

    /**
     * One operation.
     *
     * @param method HTTP method, upper case
     * @param path path template, such as {@code /orders/{id}}
     * @param summary summary or operation id, cut to 120 characters
     * @param requiredQuery names of required query parameters
     * @param hasBody whether it takes a request body
     */
    public record Operation(String method, String path, String summary, List<String> requiredQuery, boolean hasBody) {
    }

    /**
     * Reads a spec in JSON or YAML.
     *
     * @param spec the document
     * @return its outline
     * @throws IllegalArgumentException when the text is too large or not an OpenAPI or Swagger document
     */
    public static OpenApiOutline parse(String spec) {
        if (spec == null || spec.isBlank()) {
            throw new IllegalArgumentException("the spec is empty");
        }
        if (spec.length() > MAX_SPEC_CHARS) {
            throw new IllegalArgumentException("the spec is larger than 512 KB");
        }
        JsonNode root;
        try {
            root = spec.stripLeading().startsWith("{") ? JSON.readTree(spec) : YAML.readTree(spec);
        } catch (JacksonException e) {
            throw new IllegalArgumentException("the spec is not valid JSON or YAML");
        }
        if (root == null || !(root.has("openapi") || root.has("swagger")) || !root.path("paths").isObject()) {
            throw new IllegalArgumentException("this doesn't look like an OpenAPI or Swagger document");
        }
        return new OpenApiOutline(cut(root.path("info").path("title").asString(""), 120), servers(root),
                operations(root), countOperations(root) > MAX_OPERATIONS);
    }

    private static List<String> servers(JsonNode root) {
        Set<String> out = new LinkedHashSet<>();
        for (JsonNode server : root.path("servers")) {
            String url = server.path("url").asString("");
            for (Map.Entry<String, JsonNode> variable : server.path("variables").properties()) {
                url = url.replace("{" + variable.getKey() + "}", variable.getValue().path("default").asString(""));
            }
            if (isAbsoluteHttp(url)) {
                out.add(url.endsWith("/") ? url.substring(0, url.length() - 1) : url);
            }
        }
        if (root.has("swagger") && root.hasNonNull("host")) {
            String scheme = root.path("schemes").path(0).asString("https");
            String url = scheme + "://" + root.path("host").asString() + root.path("basePath").asString("");
            if (isAbsoluteHttp(url)) {
                out.add(url.endsWith("/") ? url.substring(0, url.length() - 1) : url);
            }
        }
        return List.copyOf(out);
    }

    private static boolean isAbsoluteHttp(String url) {
        try {
            URI uri = URI.create(url);
            return ("https".equals(uri.getScheme()) || "http".equals(uri.getScheme())) && uri.getHost() != null;
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    private static int countOperations(JsonNode root) {
        int count = 0;
        for (Map.Entry<String, JsonNode> path : root.path("paths").properties()) {
            for (Iterator<String> it = path.getValue().propertyNames().iterator(); it.hasNext(); ) {
                if (METHODS.contains(it.next().toLowerCase(Locale.ROOT))) {
                    count++;
                }
            }
        }
        return count;
    }

    private static List<Operation> operations(JsonNode root) {
        List<Operation> out = new ArrayList<>();
        for (Map.Entry<String, JsonNode> path : root.path("paths").properties()) {
            List<String> sharedQuery = requiredQuery(path.getValue().path("parameters"));
            for (Map.Entry<String, JsonNode> op : path.getValue().properties()) {
                String method = op.getKey().toLowerCase(Locale.ROOT);
                if (!METHODS.contains(method) || out.size() >= MAX_OPERATIONS) {
                    continue;
                }
                JsonNode node = op.getValue();
                String summary = node.path("summary").asString(node.path("operationId").asString(""));
                List<String> query = new ArrayList<>(sharedQuery);
                query.addAll(requiredQuery(node.path("parameters")));
                boolean body = node.has("requestBody")
                        || streamOf(node.path("parameters")).anyMatch(p -> "body".equals(p.path("in").asString("")));
                out.add(new Operation(method.toUpperCase(Locale.ROOT), cut(path.getKey(), 200), cut(summary, 120),
                        List.copyOf(query), body));
            }
        }
        return List.copyOf(out);
    }

    private static List<String> requiredQuery(JsonNode parameters) {
        return streamOf(parameters)
                .filter(p -> "query".equals(p.path("in").asString("")) && p.path("required").asBoolean(false))
                .map(p -> cut(p.path("name").asString(""), 60))
                .toList();
    }

    private static java.util.stream.Stream<JsonNode> streamOf(JsonNode array) {
        List<JsonNode> items = new ArrayList<>();
        array.forEach(items::add);
        return items.stream();
    }

    private static String cut(String text, int max) {
        String clean = text.replaceAll("[\\r\\n\\t]+", " ").strip();
        return clean.length() <= max ? clean : clean.substring(0, max);
    }

    /**
     * Writes the outline as compact text for a prompt, one operation per line.
     *
     * @return the outline as text
     */
    public String toPromptText() {
        StringBuilder out = new StringBuilder();
        out.append("API: ").append(title.isBlank() ? "(untitled)" : title).append('\n');
        out.append("Servers: ").append(servers.isEmpty() ? "(none listed)" : String.join(", ", servers)).append('\n');
        out.append("Operations:\n");
        for (Operation op : operations) {
            out.append("- ").append(op.method()).append(' ').append(op.path());
            if (!op.summary().isBlank()) {
                out.append(" | ").append(op.summary());
            }
            if (!op.requiredQuery().isEmpty()) {
                out.append(" | required query: ").append(String.join(", ", op.requiredQuery()));
            }
            if (op.hasBody()) {
                out.append(" | takes a body");
            }
            out.append('\n');
        }
        if (truncated) {
            out.append("(more operations were left out)\n");
        }
        return out.toString();
    }
}
