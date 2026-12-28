package io.github.kenkanike.meteor.api.runner;

import io.github.kenkanike.meteor.api.audit.AuditLog;
import io.github.kenkanike.meteor.api.web.NotFoundException;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Pairs runners with accounts and checks their tokens.
 */
@Service
public class RunnerService {

    /** Most active runners one account may pair. */
    public static final int MAX_RUNNERS = 5;

    private final RunnerRepository runners;
    private final AuditLog audit;
    private final Clock clock;

    public RunnerService(RunnerRepository runners, AuditLog audit, Clock clock) {
        this.runners = runners;
        this.audit = audit;
        this.clock = clock;
    }

    /**
     * Pairs a new runner. The token is returned once and never stored.
     *
     * @param userId owner
     * @param name a name the user recognises, such as "laptop"
     * @return the runner and its token
     */
    @Transactional
    public Paired pair(UUID userId, String name) {
        long active = runners.findByUserIdOrderByCreatedAtDesc(userId).stream().filter(Runner::isActive).count();
        if (active >= MAX_RUNNERS) {
            throw new IllegalArgumentException("an account can pair at most " + MAX_RUNNERS + " runners");
        }
        String token = RunnerTokens.newToken();
        Runner runner = runners.save(new Runner(userId, name.strip(), RunnerTokens.hash(token), Instant.now(clock)));
        audit.record(userId, "runner.paired", runner.getId().toString());
        return new Paired(runner, token);
    }

    @Transactional(readOnly = true)
    public List<Runner> list(UUID userId) {
        return runners.findByUserIdOrderByCreatedAtDesc(userId);
    }

    /**
     * Revokes a runner so its token stops working. The record stays for the audit trail.
     *
     * @param userId owner
     * @param runnerId runner to revoke
     */
    @Transactional
    public void revoke(UUID userId, UUID runnerId) {
        Runner runner = runners.findByIdAndUserId(runnerId, userId).orElseThrow(() -> new NotFoundException("runner"));
        runner.revoke(Instant.now(clock));
        audit.record(userId, "runner.revoked", runnerId.toString());
    }

    /**
     * Finds the active runner for a token and records that it was seen.
     *
     * @param token bearer token from the runner
     * @param runnerVersion version the runner reports
     * @return the runner, or empty when the token is unknown or revoked
     */
    @Transactional
    public Optional<Runner> authenticate(String token, String runnerVersion) {
        if (!RunnerTokens.looksValid(token)) {
            return Optional.empty();
        }
        return runners.findByTokenHash(RunnerTokens.hash(token))
                .filter(Runner::isActive)
                .map(runner -> {
                    runner.seen(runnerVersion, Instant.now(clock));
                    return runner;
                });
    }

    /**
     * A newly paired runner and its one-time token.
     *
     * @param runner the runner
     * @param token the token, shown to the user once
     */
    public record Paired(Runner runner, String token) {
    }
}
