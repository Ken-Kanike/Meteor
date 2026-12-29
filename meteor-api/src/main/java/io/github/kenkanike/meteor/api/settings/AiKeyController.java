package io.github.kenkanike.meteor.api.settings;

import io.github.kenkanike.meteor.api.ai.AiGateway;
import io.github.kenkanike.meteor.api.security.MeteorPrincipal;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * The signed-in person's own AI keys. Keys go in and never come back out.
 */
@RestController
@RequestMapping("/api/v1/settings/ai-keys")
public class AiKeyController {

    private final AiKeyService keys;
    private final AiGateway ai;

    public AiKeyController(AiKeyService keys, AiGateway ai) {
        this.keys = keys;
        this.ai = ai;
    }

    @GetMapping
    public KeysView list(@AuthenticationPrincipal MeteorPrincipal me) {
        return new KeysView(keys.storageReady(), keys.list(me.userId()));
    }

    @PutMapping("/{provider}")
    public AiKeyService.KeyStatus save(@AuthenticationPrincipal MeteorPrincipal me, @PathVariable String provider,
                                       @RequestBody NewKey body) {
        return keys.save(me.userId(), provider, body == null ? null : body.apiKey());
    }

    @DeleteMapping("/{provider}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void remove(@AuthenticationPrincipal MeteorPrincipal me, @PathVariable String provider) {
        keys.remove(me.userId(), provider);
    }

    @PostMapping("/{provider}/check")
    public CheckResult check(@AuthenticationPrincipal MeteorPrincipal me, @PathVariable String provider) {
        String name = keys.known(provider);
        String key = keys.keysFor(me.userId()).get(name);
        if (key == null) {
            return new CheckResult(false, "no " + name + " key is saved");
        }
        return ai.check(name, key)
                .map(reason -> new CheckResult(false, reason))
                .orElseGet(() -> new CheckResult(true, null));
    }

    /**
     * A key to save.
     *
     * @param apiKey the key, as copied from the provider's console
     */
    public record NewKey(String apiKey) {
        @Override
        public String toString() {
            return "NewKey[apiKey=***]";
        }
    }

    /**
     * The settings page's view.
     *
     * @param storageReady whether this server can store keys
     * @param keys one entry per provider
     */
    public record KeysView(boolean storageReady, List<AiKeyService.KeyStatus> keys) {
    }

    /**
     * Whether a saved key worked.
     *
     * @param ok true when the provider answered
     * @param reason why not, or null
     */
    public record CheckResult(boolean ok, String reason) {
    }
}
