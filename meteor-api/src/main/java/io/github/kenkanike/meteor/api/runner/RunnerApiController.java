package io.github.kenkanike.meteor.api.runner;

import io.github.kenkanike.meteor.api.security.RunnerAuthentication;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Endpoints the runner calls with its pairing token.
 */
@RestController
@RequestMapping("/api/v1/runner")
public class RunnerApiController {

    @GetMapping("/whoami")
    public WhoAmI whoami(RunnerAuthentication runner) {
        return new WhoAmI(runner.runnerId());
    }

    public record WhoAmI(UUID runnerId) {
    }
}
