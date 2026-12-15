package com.smartservice.backend.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

@Entity
@Table(name = "outbox_events")
public class OutboxEvent {
    public static final String PENDING = "PENDING";
    public static final String PROCESSING = "PROCESSING";
    public static final String COMPLETED = "COMPLETED";
    public static final String DEAD = "DEAD";
    public static final String SUPERSEDED = "SUPERSEDED";
    public static final String ASSIGN_COMPLAINT = "ASSIGN_COMPLAINT";
    public static final String DESIRED_ASSIGNMENT = "DESIRED_ASSIGNMENT";
    public static final String RECONCILE_ASSIGNMENT = "RECONCILE_ASSIGNMENT";
    public static final String LIFECYCLE = "LIFECYCLE";

    @Id
    private UUID id;
    @Column(name = "complaint_id", nullable = false)
    private Long complaintId;
    @Column(name = "event_type", nullable = false)
    private String eventType;
    @Column(name = "aggregate_version", nullable = false)
    private long aggregateVersion;
    @Column(name = "idempotency_key", nullable = false, length = 100)
    private String idempotencyKey;
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, columnDefinition = "jsonb")
    private Map<String, String> payload;
    @Column(nullable = false)
    private String status = PENDING;
    @Column(nullable = false)
    private int attempts;
    @Column(name = "next_attempt_at", nullable = false)
    private Instant nextAttemptAt;
    @Column(name = "claimed_until")
    private Instant claimedUntil;
    @Column(name = "failure_reason", length = 1000)
    private String failureReason;
    @Column(name = "created_at", nullable = false)
    private Instant createdAt;
    @Column(name = "processed_at")
    private Instant processedAt;

    protected OutboxEvent() {}

    public OutboxEvent(Long complaintId, long aggregateVersion, Map<String, String> payload) {
        this(complaintId, DESIRED_ASSIGNMENT, aggregateVersion, payload);
    }

    public OutboxEvent(Long complaintId, String eventType, long aggregateVersion, Map<String, String> payload) {
        this(complaintId, eventType, aggregateVersion, payload,
                payload.getOrDefault("idempotencyKey", UUID.randomUUID().toString()));
    }

    public OutboxEvent(Long complaintId, String eventType, long aggregateVersion, Map<String, String> payload,
            String idempotencyKey) {
        this.id = UUID.randomUUID();
        this.complaintId = complaintId;
        this.eventType = eventType;
        this.aggregateVersion = aggregateVersion;
        this.idempotencyKey = idempotencyKey;
        this.payload = payload;
        this.status = PENDING;
        this.attempts = 0;
        this.createdAt = Instant.now();
        this.nextAttemptAt = this.createdAt;
    }

    public UUID getId() { return id; }
    public Long getComplaintId() { return complaintId; }
    public String getEventType() { return eventType; }
    public long getAggregateVersion() { return aggregateVersion; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public Map<String, String> getPayload() { return payload; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public int getAttempts() { return attempts; }
    public void setAttempts(int attempts) { this.attempts = attempts; }
    public Instant getNextAttemptAt() { return nextAttemptAt; }
    public void setNextAttemptAt(Instant nextAttemptAt) { this.nextAttemptAt = nextAttemptAt; }
    public Instant getClaimedUntil() { return claimedUntil; }
    public void setClaimedUntil(Instant claimedUntil) { this.claimedUntil = claimedUntil; }
    public String getFailureReason() { return failureReason; }
    public void setFailureReason(String failureReason) { this.failureReason = failureReason; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getProcessedAt() { return processedAt; }
    public void setProcessedAt(Instant processedAt) { this.processedAt = processedAt; }
}
