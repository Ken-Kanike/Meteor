package io.github.kenkanike.meteor.api.ai;

import org.springframework.ai.chat.model.ChatModel;

/**
 * A configured AI provider.
 *
 * @param name short name, such as gemini
 * @param model model name, stored with each report
 * @param chat the chat client
 */
public record AiProvider(String name, String model, ChatModel chat) {
}
