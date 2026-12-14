package com.smartservice.backend.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "reconciliation_operations")
public class ReconciliationOperation {
    public static final String REVIEW_REQUIRED = "REVIEW_REQUIRED";
    public static final String PROPOSED = "PROPOSED";
    public static final String APPROVED = "APPROVED";
    public static final String APPLYING = "APPLYING";
    public static final String COMPLETED = "COMPLETED";
    public static final String FAILED_RETRYABLE = "FAILED_RETRYABLE";
    public static final String BLOCKED_MANUAL = "BLOCKED_MANUAL";
    public static final String CANCELLED = "CANCELLED";
    public static final String BLOCKED_ACTION = "BLOCKED_MANUAL";

    @Id private UUID id;
    @Column(name = "complaint_id", nullable = false) private Long complaintId;
    @Column(name = "dead_event_id") private UUID deadEventId;
    @Column(name = "preview_fingerprint", nullable = false, length = 64) private String previewFingerprint;
    @Column(name = "source_lifecycle_version", nullable = false) private long sourceLifecycleVersion;
    @Column(name = "source_status", nullable = false, length = 32) private String sourceStatus;
    @Column(name = "downstream_lifecycle_version") private Long downstreamLifecycleVersion;
    @Column(name = "downstream_assignment_id") private Integer downstreamAssignmentId;
    @Column(name = "downstream_status", length = 32) private String downstreamStatus;
    @Column(name = "downstream_last_command", length = 32) private String downstreamLastCommand;
    @Column(name = "downstream_idempotency_fingerprint", length = 64) private String downstreamIdempotencyFingerprint;
    @Column(name = "downstream_employee_id") private Integer downstreamEmployeeId;
    @Column(name = "downstream_department", length = 100) private String downstreamDepartment;
    @Column(name = "compensation_type", nullable = false, length = 40) private String compensationType;
    @Column(nullable = false, length = 1000) private String reason;
    @Column(name = "requesting_admin_id", nullable = false) private Long requestingAdminId;
    @Column(name = "approving_admin_id") private Long approvingAdminId;
    @Column(name = "approved_at") private Instant approvedAt;
    @Column(name = "executing_admin_id") private Long executingAdminId;
    @Column(name = "execution_started_at") private Instant executionStartedAt;
    @Column(name = "cancelled_by") private Long cancelledBy;
    @Column(name = "cancelled_at") private Instant cancelledAt;
    @Column(name = "execution_state", nullable = false, length = 24) private String executionState;
    @Column(name = "idempotency_key", nullable = false, unique = true, length = 100) private String idempotencyKey;
    @Column(name = "before_state_fingerprint", nullable = false, length = 64) private String beforeStateFingerprint;
    @Column(name = "after_state_fingerprint", length = 64) private String afterStateFingerprint;
    @Column(name = "attempt_count", nullable = false) private int attemptCount;
    @Column(name = "last_failure_category", length = 64) private String lastFailureCategory;
    @Column(name = "created_at", nullable = false) private Instant createdAt;
    @Column(name = "updated_at", nullable = false) private Instant updatedAt;
    @Column(name = "completed_at") private Instant completedAt;

    public ReconciliationOperation() {}

    public UUID getId() { return id; }
    public void setId(UUID value) { id = value; }
    public Long getComplaintId() { return complaintId; }
    public void setComplaintId(Long value) { complaintId = value; }
    public UUID getDeadEventId() { return deadEventId; }
    public void setDeadEventId(UUID value) { deadEventId = value; }
    public String getPreviewFingerprint() { return previewFingerprint; }
    public void setPreviewFingerprint(String value) { previewFingerprint = value; }
    public long getSourceLifecycleVersion() { return sourceLifecycleVersion; }
    public void setSourceLifecycleVersion(long value) { sourceLifecycleVersion = value; }
    public String getSourceStatus() { return sourceStatus; }
    public void setSourceStatus(String value) { sourceStatus = value; }
    public Long getDownstreamLifecycleVersion() { return downstreamLifecycleVersion; }
    public void setDownstreamLifecycleVersion(Long value) { downstreamLifecycleVersion = value; }
    public Integer getDownstreamAssignmentId() { return downstreamAssignmentId; }
    public void setDownstreamAssignmentId(Integer value) { downstreamAssignmentId = value; }
    public String getDownstreamStatus() { return downstreamStatus; }
    public void setDownstreamStatus(String value) { downstreamStatus = value; }
    public String getDownstreamLastCommand() { return downstreamLastCommand; }
    public void setDownstreamLastCommand(String value) { downstreamLastCommand = value; }
    public String getDownstreamIdempotencyFingerprint() { return downstreamIdempotencyFingerprint; }
    public void setDownstreamIdempotencyFingerprint(String value) { downstreamIdempotencyFingerprint = value; }
    public Integer getDownstreamEmployeeId() { return downstreamEmployeeId; }
    public void setDownstreamEmployeeId(Integer value) { downstreamEmployeeId = value; }
    public String getDownstreamDepartment() { return downstreamDepartment; }
    public void setDownstreamDepartment(String value) { downstreamDepartment = value; }
    public String getCompensationType() { return compensationType; }
    public void setCompensationType(String value) { compensationType = value; }
    public String getReason() { return reason; }
    public void setReason(String value) { reason = value; }
    public Long getRequestingAdminId() { return requestingAdminId; }
    public void setRequestingAdminId(Long value) { requestingAdminId = value; }
    public Long getApprovingAdminId() { return approvingAdminId; }
    public void setApprovingAdminId(Long value) { approvingAdminId = value; }
    public Instant getApprovedAt() { return approvedAt; }
    public void setApprovedAt(Instant value) { approvedAt = value; }
    public Long getExecutingAdminId() { return executingAdminId; }
    public void setExecutingAdminId(Long value) { executingAdminId = value; }
    public Instant getExecutionStartedAt() { return executionStartedAt; }
    public void setExecutionStartedAt(Instant value) { executionStartedAt = value; }
    public Long getCancelledBy() { return cancelledBy; }
    public void setCancelledBy(Long value) { cancelledBy = value; }
    public Instant getCancelledAt() { return cancelledAt; }
    public void setCancelledAt(Instant value) { cancelledAt = value; }
    public String getExecutionState() { return executionState; }
    public void setExecutionState(String value) { executionState = value; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public void setIdempotencyKey(String value) { idempotencyKey = value; }
    public String getBeforeStateFingerprint() { return beforeStateFingerprint; }
    public void setBeforeStateFingerprint(String value) { beforeStateFingerprint = value; }
    public String getAfterStateFingerprint() { return afterStateFingerprint; }
    public void setAfterStateFingerprint(String value) { afterStateFingerprint = value; }
    public int getAttemptCount() { return attemptCount; }
    public void setAttemptCount(int value) { attemptCount = value; }
    public String getLastFailureCategory() { return lastFailureCategory; }
    public void setLastFailureCategory(String value) { lastFailureCategory = value; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant value) { createdAt = value; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant value) { updatedAt = value; }
    public Instant getCompletedAt() { return completedAt; }
    public void setCompletedAt(Instant value) { completedAt = value; }
}
