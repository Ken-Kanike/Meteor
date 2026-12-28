package io.github.kenkanike.meteor.api.run;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/**
 * One execution of a plan by a runner.
 */
@Entity
@Table(name = "run")
public class Run {

    @Id
    private UUID id;

    @Column(name = "plan_id", nullable = false)
    private UUID planId;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "runner_id")
    private UUID runnerId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private RunStatus status;

    @Column(nullable = false)
    private int users;

    @Column(name = "ramp_up_seconds", nullable = false)
    private int rampUpSeconds;

    @Column(name = "hold_seconds", nullable = false)
    private int holdSeconds;

    @Column(name = "stop_reason")
    private String stopReason;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "started_at")
    private Instant startedAt;

    @Column(name = "ended_at")
    private Instant endedAt;

    protected Run() {
    }

    public Run(UUID planId, UUID userId, UUID runnerId, int users, int rampUpSeconds, int holdSeconds, Instant now) {
        this.id = UUID.randomUUID();
        this.planId = planId;
        this.userId = userId;
        this.runnerId = runnerId;
        this.status = RunStatus.QUEUED;
        this.users = users;
        this.rampUpSeconds = rampUpSeconds;
        this.holdSeconds = holdSeconds;
        this.createdAt = now;
    }

    void started(Instant now) {
        requireStatus(RunStatus.CLAIMED, RunStatus.RUNNING);
        status = RunStatus.RUNNING;
        startedAt = now;
    }

    void askToStop(String reason, Instant now) {
        if (status == RunStatus.QUEUED) {
            status = RunStatus.CANCELLED;
            stopReason = reason;
            endedAt = now;
        } else if (status == RunStatus.CLAIMED || status == RunStatus.RUNNING) {
            status = RunStatus.STOPPING;
            stopReason = reason;
        }
    }

    void finished(String reason, Instant now) {
        requireStatus(RunStatus.CLAIMED, RunStatus.RUNNING, RunStatus.STOPPING);
        status = RunStatus.DONE;
        if (reason != null) {
            stopReason = reason;
        }
        endedAt = now;
    }

    void failed(String reason, Instant now) {
        if (!status.isActive()) {
            return;
        }
        status = RunStatus.FAILED;
        stopReason = reason;
        endedAt = now;
    }

    private void requireStatus(RunStatus... allowed) {
        for (RunStatus s : allowed) {
            if (status == s) {
                return;
            }
        }
        throw new IllegalStateException("run is " + status);
    }

    public UUID getId() {
        return id;
    }

    public UUID getPlanId() {
        return planId;
    }

    public UUID getUserId() {
        return userId;
    }

    public UUID getRunnerId() {
        return runnerId;
    }

    public RunStatus getStatus() {
        return status;
    }

    public int getUsers() {
        return users;
    }

    public int getRampUpSeconds() {
        return rampUpSeconds;
    }

    public int getHoldSeconds() {
        return holdSeconds;
    }

    public String getStopReason() {
        return stopReason;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getStartedAt() {
        return startedAt;
    }

    public Instant getEndedAt() {
        return endedAt;
    }
}
