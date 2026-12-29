package io.github.kenkanike.meteor.api.ai;

/**
 * An AI provider Meteor can call with a person's own key.
 *
 * @param vendor which company runs it
 * @param model model name, stored with each report
 * @param baseUrl the provider's OpenAI-compatible address
 */
public record AiProvider(AiVendor vendor, String model, String baseUrl) {

    /**
     * The provider's short name.
     *
     * @return name such as gemini
     */
    public String name() {
        return vendor.id();
    }
}
