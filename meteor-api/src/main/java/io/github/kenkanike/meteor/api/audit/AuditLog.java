package io.github.kenkanike.meteor.api.audit;

import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Records who did what, so abuse can be traced to an account.
 */
@Service
public class AuditLog {

    private final AuditEventRepository events;
    private final Clock clock;

    public AuditLog(AuditEventRepository events, Clock clock) {
        this.events = events;
        this.clock = clock;
    }

    /**
     * Records an action.
     *
     * @param userId who acted, may be null for system actions
     * @param action short action name, such as {@code runner.paired}
     * @param subject what it acted on, such as a host or run id; never a secret
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void record(UUID userId, String action, String subject) {
        String trimmed = subject == null || subject.length() <= 300 ? subject : subject.substring(0, 300);
        events.save(new AuditEvent(userId, action, trimmed, Instant.now(clock)));
    }
}
