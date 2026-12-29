package io.github.kenkanike.meteor.api.ai;

/**
 * An AI provider Meteor can call with a person's own key.
 *
 * @param name short name, such as gemini, also used as the key's name on the settings page
 * @param model model name, stored with each report
 * @param baseUrl the provider's OpenAI-compatible address
 */
public record AiProvider(String name, String model, String baseUrl) {
}
