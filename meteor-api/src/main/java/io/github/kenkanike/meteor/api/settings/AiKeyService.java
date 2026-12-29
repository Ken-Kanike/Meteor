package io.github.kenkanike.meteor.api.settings;

import io.github.kenkanike.meteor.api.ai.AiKeySource;
import io.github.kenkanike.meteor.api.ai.AiProvider;
import io.github.kenkanike.meteor.api.audit.AuditLog;
import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Saves, lists and removes each person's own AI keys. Keys are encrypted with {@link SecretCipher} before they are
 * stored and are never sent back to the browser; the settings page only learns which providers have one.
 */
@Service
public class AiKeyService implements AiKeySource {

    private static final Logger LOG = LoggerFactory.getLogger(AiKeyService.class);
    /** Provider keys are long runs of letters, digits and a few separators. */
    private static final Pattern KEY_SHAPE = Pattern.compile("[A-Za-z0-9_\\-.]{20,200}");

    private final UserAiKeyRepository keys;
    private final SecretCipher cipher;
    private final List<String> providers;
    private final AuditLog audit;
    private final Clock clock;

    public AiKeyService(UserAiKeyRepository keys, SecretCipher cipher, List<AiProvider> providers, AuditLog audit,
                        Clock clock) {
        this.keys = keys;
        this.cipher = cipher;
        this.providers = providers.stream().map(AiProvider::name).toList();
        this.audit = audit;
        this.clock = clock;
    }

    /**
     * Which providers the person has a key for.
     *
     * @param userId the person
     * @return one entry per provider this server knows, in the order they are tried
     */
    @Transactional(readOnly = true)
    public List<KeyStatus> list(UUID userId) {
        Map<String, UserAiKey> saved = new LinkedHashMap<>();
        keys.findByUserId(userId).forEach(k -> saved.put(k.getProvider(), k));
        return providers.stream()
                .map(name -> {
                    UserAiKey key = saved.get(name);
                    return new KeyStatus(name, key != null, key == null ? null : key.getUpdatedAt());
                })
                .toList();
    }

    /** Whether this server can store keys at all. */
    public boolean storageReady() {
        return cipher.configured();
    }

    /**
     * Saves or replaces a key.
     *
     * @param userId the person
     * @param provider gemini or groq
     * @param apiKey the key, as copied from the provider's console
     * @return the provider's new status
     */
    @Transactional
    public KeyStatus save(UUID userId, String provider, String apiKey) {
        String name = known(provider);
        String key = shape(apiKey);
        byte[] sealed = cipher.encrypt(key, context(userId, name));
        Instant now = Instant.now(clock);
        UserAiKey stored = keys.findByUserIdAndProvider(userId, name)
                .map(existing -> {
                    existing.replace(sealed, now);
                    return existing;
                })
                .orElseGet(() -> keys.save(new UserAiKey(userId, name, sealed, now)));
        audit.record(userId, "ai-key.saved", name);
        return new KeyStatus(name, true, stored.getUpdatedAt());
    }

    /**
     * Removes a key. Removing a key that isn't there does nothing.
     *
     * @param userId the person
     * @param provider gemini or groq
     */
    @Transactional
    public void remove(UUID userId, String provider) {
        String name = known(provider);
        keys.findByUserIdAndProvider(userId, name).ifPresent(key -> {
            keys.delete(key);
            audit.record(userId, "ai-key.removed", name);
        });
    }

    @Override
    @Transactional(readOnly = true)
    public Map<String, String> keysFor(UUID userId) {
        if (!cipher.configured()) {
            return Map.of();
        }
        Map<String, String> out = new LinkedHashMap<>();
        for (UserAiKey key : keys.findByUserId(userId)) {
            try {
                out.put(key.getProvider(), cipher.decrypt(key.getCiphertext(), context(userId, key.getProvider())));
            } catch (IllegalStateException e) {
                // A changed METEOR_SECRETS_KEY makes old keys unreadable; the person saves them again.
                LOG.warn("A saved {} key could not be decrypted", key.getProvider());
            }
        }
        return out;
    }

    /**
     * Checks a provider name.
     *
     * @param provider a name from the request
     * @return the name in its stored form
     * @throws IllegalArgumentException when this server has no such provider
     */
    public String known(String provider) {
        String name = provider == null ? "" : provider.strip().toLowerCase(java.util.Locale.ROOT);
        if (!providers.contains(name)) {
            throw new IllegalArgumentException("unknown AI provider; use one of " + providers);
        }
        return name;
    }

    private static String shape(String apiKey) {
        String key = apiKey == null ? "" : apiKey.strip();
        if (!KEY_SHAPE.matcher(key).matches()) {
            throw new IllegalArgumentException("that doesn't look like an API key; paste the whole key with no spaces");
        }
        return key;
    }

    private static String context(UUID userId, String provider) {
        return "ai-key/" + userId + "/" + provider;
    }

    /**
     * What the settings page shows about one provider. The key itself is never included.
     *
     * @param provider gemini or groq
     * @param saved whether a key is saved
     * @param updatedAt when it was last saved, or null
     */
    public record KeyStatus(String provider, boolean saved, Instant updatedAt) {
    }
}
