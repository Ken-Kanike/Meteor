package io.github.kenkanike.meteor.api.target;

import io.github.kenkanike.meteor.api.audit.AuditLog;
import io.github.kenkanike.meteor.api.runner.RunnerTokens;
import io.github.kenkanike.meteor.api.web.NotFoundException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Lets users prove they own a host before Meteor sends it any load.
 *
 * <p>Each check gets a fresh random challenge. Only its hash is stored; a host passes when the value it publishes
 * hashes to the stored hash.
 */
@Service
public class TargetService {

    /** Prefix of every challenge value, so a stray record can't match by accident. */
    public static final String CHALLENGE_PREFIX = "meteor-verify=";

    /** Most hosts one account may register. */
    public static final int MAX_TARGETS = 20;

    private static final SecureRandom RANDOM = new SecureRandom();

    private final TargetRepository targets;
    private final List<ChallengeSource> sources;
    private final AuditLog audit;
    private final Clock clock;

    public TargetService(TargetRepository targets, List<ChallengeSource> sources, AuditLog audit, Clock clock) {
        this.targets = targets;
        this.sources = List.copyOf(sources);
        this.audit = audit;
        this.clock = clock;
    }

    /**
     * Starts (or restarts) an ownership check for a host.
     *
     * @param userId owner
     * @param rawHost host name as typed
     * @param method how ownership will be shown
     * @return the target and the challenge to publish, shown once
     */
    @Transactional
    public NewChallenge start(UUID userId, String rawHost, VerificationMethod method) {
        String host = Hostnames.normalise(rawHost);
        String challenge = CHALLENGE_PREFIX + randomValue();
        String hash = RunnerTokens.hash(challenge);
        Target target = targets.findByUserIdAndHost(userId, host)
                .map(existing -> {
                    existing.restart(method, hash);
                    return existing;
                })
                .orElseGet(() -> {
                    if (targets.findByUserIdOrderByHost(userId).size() >= MAX_TARGETS) {
                        throw new IllegalArgumentException("an account can register at most " + MAX_TARGETS + " hosts");
                    }
                    return targets.save(new Target(userId, host, method, hash, Instant.now(clock)));
                });
        audit.record(userId, "target.challenge", host);
        return new NewChallenge(target, challenge);
    }

    /**
     * Checks whether the host now publishes its challenge.
     *
     * @param userId owner
     * @param targetId target to check
     * @return the target with its new status
     */
    @Transactional
    public Target verify(UUID userId, UUID targetId) {
        Target target = targets.findByIdAndUserId(targetId, userId).orElseThrow(() -> new NotFoundException("target"));
        ChallengeSource source = sources.stream()
                .filter(s -> s.method() == target.getMethod())
                .findFirst()
                .orElse(null);
        Instant now = Instant.now(clock);
        boolean found = source != null && source.read(target.getHost()).stream()
                .map(String::strip)
                .anyMatch(value -> RunnerTokens.hash(value).equals(target.getChallengeHash()));
        if (found) {
            target.markVerified(now);
            audit.record(userId, "target.verified", target.getHost());
        } else {
            target.markFailed(now);
            audit.record(userId, "target.failed", target.getHost());
        }
        return target;
    }

    @Transactional(readOnly = true)
    public List<Target> list(UUID userId) {
        return targets.findByUserIdOrderByHost(userId);
    }

    /**
     * Hosts this user may send load to right now.
     *
     * @param userId owner
     * @return verified, unexpired hosts
     */
    @Transactional(readOnly = true)
    public Set<String> verifiedHosts(UUID userId) {
        Instant now = Instant.now(clock);
        return targets.findByUserIdOrderByHost(userId).stream()
                .filter(t -> t.isVerifiedAt(now))
                .map(Target::getHost)
                .collect(Collectors.toUnmodifiableSet());
    }

    @Transactional
    public void remove(UUID userId, UUID targetId) {
        Target target = targets.findByIdAndUserId(targetId, userId).orElseThrow(() -> new NotFoundException("target"));
        targets.delete(target);
        audit.record(userId, "target.removed", target.getHost());
    }

    private static String randomValue() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    /**
     * A started check and the value to publish.
     *
     * @param target the target
     * @param challenge value to publish in the DNS record or file
     */
    public record NewChallenge(Target target, String challenge) {
    }
}
