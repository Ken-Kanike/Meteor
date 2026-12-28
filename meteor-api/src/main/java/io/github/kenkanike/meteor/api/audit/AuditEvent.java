package io.github.kenkanike.meteor.api.audit;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import java.time.Instant;
import java.util.UUID;

/**
 * One recorded action, such as a verification or a run start. Never holds secrets.
 */
@Entity
@Table(name = "audit_event")
public class AuditEvent {

    @Id
    private UUID id;

    @Column(name = "user_id")
    private UUID userId;

    @Column(nullable = false)
    private String action;

    private String subject;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "ip_hash")
    private String ipHash;

    @Column(nullable = false)
    private Instant at;

    protected AuditEvent() {
    }

    public AuditEvent(UUID userId, String action, String subject, Instant at) {
        this.id = UUID.randomUUID();
        this.userId = userId;
        this.action = action;
        this.subject = subject;
        this.at = at;
    }

    public UUID getUserId() {
        return userId;
    }

    public String getAction() {
        return action;
    }

    public String getSubject() {
        return subject;
    }

    public Instant getAt() {
        return at;
    }
}
