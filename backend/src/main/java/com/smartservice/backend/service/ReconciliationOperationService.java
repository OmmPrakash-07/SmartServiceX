package com.smartservice.backend.service;

import com.smartservice.backend.controller.RecoveryController;
import com.smartservice.backend.entity.ReconciliationOperation;
import com.smartservice.backend.repository.ReconciliationOperationRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
public class ReconciliationOperationService {
    private final ReconciliationOperationRepository operations;

    public ReconciliationOperationService(ReconciliationOperationRepository operations) {
        this.operations = operations;
    }

    @Transactional
    public ReconciliationOperation propose(RecoveryController.ReconciliationPreview preview, String reason,
            String idempotencyKey, Long adminId) {
        if ("CONSISTENT".equals(preview.diagnosis())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "No reconciliation operation is required");
        }
        if (!"MANUAL_REVIEW_REQUIRED".equals(preview.proposal())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "No structured recovery proposal is available");
        }
        String key = idempotencyKey == null || idempotencyKey.isBlank()
                ? "recovery:" + UUID.randomUUID() : "recovery:" + idempotencyKey.trim();
        var existing = operations.findByIdempotencyKey(key);
        if (existing.isPresent()) {
            var operation = existing.get();
            if (!operation.getComplaintId().equals(preview.complaintId())
                    || !operation.getPreviewFingerprint().equals(preview.stateFingerprint())
                    || !operation.getReason().equals(reason)) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Idempotency key is already bound to another proposal");
            }
            return operation;
        }
        var operation = new ReconciliationOperation();
        operation.setId(UUID.randomUUID());
        operation.setComplaintId(preview.complaintId());
        operation.setDeadEventId(preview.eventHistory().stream().filter(e -> "DEAD".equals(e.status()))
                .map(RecoveryController.EventView::eventId).findFirst().orElse(null));
        operation.setPreviewFingerprint(preview.stateFingerprint());
        operation.setSourceLifecycleVersion(preview.javaState().lifecycleVersion());
        operation.setSourceStatus(preview.javaState().status());
        if (preview.assignmentState() != null) {
            var downstream = preview.assignmentState();
            operation.setDownstreamLifecycleVersion(downstream.lifecycleVersion());
            operation.setDownstreamAssignmentId(downstream.assignmentId() == null ? null : Math.toIntExact(downstream.assignmentId()));
            operation.setDownstreamStatus(downstream.status());
            operation.setDownstreamLastCommand(downstream.lastCommand());
            operation.setDownstreamIdempotencyFingerprint(downstream.idempotencyKey());
            operation.setDownstreamEmployeeId(downstream.employeeId());
            operation.setDownstreamDepartment(downstream.department());
        }
        operation.setCompensationType(ReconciliationOperation.BLOCKED_ACTION);
        operation.setReason(reason);
        operation.setRequestingAdminId(adminId);
        operation.setExecutionState(ReconciliationOperation.PROPOSED);
        operation.setIdempotencyKey(key);
        operation.setBeforeStateFingerprint(preview.stateFingerprint());
        operation.setAttemptCount(0);
        operation.setCreatedAt(Instant.now());
        operation.setUpdatedAt(operation.getCreatedAt());
        return operations.save(operation);
    }

    @Transactional
    public ActionResult approve(UUID operationId, String currentFingerprint, Long adminId) {
        var operation = getForUpdate(operationId);
        if (operation.getRequestingAdminId().equals(adminId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "A different administrator must approve this proposal");
        }
        if (ReconciliationOperation.APPROVED.equals(operation.getExecutionState())) {
            if (!operation.getPreviewFingerprint().equals(currentFingerprint)) {
                operation.setExecutionState(ReconciliationOperation.CANCELLED);
                operation.setLastFailureCategory("STATE_CHANGED_AFTER_APPROVAL");
                operation.setCancelledBy(adminId);
                operation.setCancelledAt(Instant.now());
                operation.setUpdatedAt(operation.getCancelledAt());
                return new ActionResult(operations.save(operation), true);
            }
            return new ActionResult(operation, false);
        }
        requireState(operation, ReconciliationOperation.PROPOSED);
        if (!operation.getPreviewFingerprint().equals(currentFingerprint)) {
            operation.setExecutionState(ReconciliationOperation.CANCELLED);
            operation.setLastFailureCategory("PREVIEW_STALE");
            operation.setCancelledBy(adminId);
            operation.setCancelledAt(Instant.now());
            operation.setUpdatedAt(Instant.now());
            return new ActionResult(operations.save(operation), true);
        }
        if (ReconciliationOperation.BLOCKED_MANUAL.equals(operation.getExecutionState())
                || ReconciliationOperation.COMPLETED.equals(operation.getExecutionState())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Repair operation is already terminal");
        }
        operation.setApprovingAdminId(adminId);
        operation.setApprovedAt(Instant.now());
        operation.setExecutionState(ReconciliationOperation.APPROVED);
        operation.setUpdatedAt(Instant.now());
        return new ActionResult(operations.save(operation), false);
    }

    /** Executes only the bounded BLOCKED_MANUAL outcome; no complaint or assignment row is ever changed. */
    @Transactional
    public ActionResult execute(UUID operationId, String currentFingerprint, Long adminId) {
        var operation = getForUpdate(operationId);
        if (ReconciliationOperation.BLOCKED_MANUAL.equals(operation.getExecutionState())) {
            return new ActionResult(operation, false);
        }
        requireState(operation, ReconciliationOperation.APPROVED);
        if (!operation.getPreviewFingerprint().equals(currentFingerprint)) {
            operation.setExecutionState(ReconciliationOperation.CANCELLED);
            operation.setLastFailureCategory("STATE_CHANGED_BEFORE_EXECUTION");
            operation.setCancelledBy(adminId);
            operation.setCancelledAt(Instant.now());
            operation.setAttemptCount(operation.getAttemptCount() + 1);
            operation.setUpdatedAt(Instant.now());
            return new ActionResult(operations.save(operation), true);
        }
        operation.setExecutionState(ReconciliationOperation.APPLYING);
        operation.setExecutingAdminId(adminId);
        operation.setExecutionStartedAt(Instant.now());
        operation.setAttemptCount(operation.getAttemptCount() + 1);
        operation.setUpdatedAt(Instant.now());
        operation.setAfterStateFingerprint(currentFingerprint);
        operation.setExecutionState(ReconciliationOperation.BLOCKED_MANUAL);
        operation.setLastFailureCategory("INSUFFICIENT_EVIDENCE");
        operation.setCompletedAt(Instant.now());
        operation.setUpdatedAt(operation.getCompletedAt());
        return new ActionResult(operations.save(operation), false);
    }

    @Transactional
    public ReconciliationOperation cancel(UUID operationId, Long adminId) {
        var operation = getForUpdate(operationId);
        if (ReconciliationOperation.CANCELLED.equals(operation.getExecutionState())) return operation;
        if (!ReconciliationOperation.PROPOSED.equals(operation.getExecutionState())
                && !ReconciliationOperation.APPROVED.equals(operation.getExecutionState())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Operation can no longer be cancelled");
        }
        operation.setExecutionState(ReconciliationOperation.CANCELLED);
        operation.setCancelledBy(adminId);
        operation.setCancelledAt(Instant.now());
        operation.setUpdatedAt(Instant.now());
        return operations.save(operation);
    }

    @Transactional(readOnly = true)
    public ReconciliationOperation get(UUID operationId) {
        return operations.findById(operationId).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Repair operation not found"));
    }

    @Transactional(readOnly = true)
    public List<ReconciliationOperation> history(Long complaintId) {
        return operations.findByComplaintIdOrderByCreatedAtDesc(complaintId);
    }

    private ReconciliationOperation getForUpdate(UUID operationId) {
        return operations.findByIdForUpdate(operationId).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Repair operation not found"));
    }

    private void requireState(ReconciliationOperation operation, String expected) {
        if (!expected.equals(operation.getExecutionState())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Repair operation state changed");
        }
    }

    public record ActionResult(ReconciliationOperation operation, boolean stale) {}
}
