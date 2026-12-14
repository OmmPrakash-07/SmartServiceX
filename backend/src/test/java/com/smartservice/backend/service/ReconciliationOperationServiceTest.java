package com.smartservice.backend.service;

import com.smartservice.backend.entity.ReconciliationOperation;
import com.smartservice.backend.repository.ReconciliationOperationRepository;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class ReconciliationOperationServiceTest {
    @Test
    void blocksManualReviewOnlyAfterSecondAdminApprovalAndKeepsStateFingerprint() {
        var repository = mock(ReconciliationOperationRepository.class);
        var service = new ReconciliationOperationService(repository);
        var operation = approvedOperation();
        when(repository.findByIdForUpdate(operation.getId())).thenReturn(Optional.of(operation));
        when(repository.save(any())).thenAnswer(call -> call.getArgument(0));

        var result = service.execute(operation.getId(), "before-fingerprint", 12L);

        assertEquals(ReconciliationOperation.BLOCKED_MANUAL, result.operation().getExecutionState());
        assertEquals("before-fingerprint", result.operation().getBeforeStateFingerprint());
        assertEquals("before-fingerprint", result.operation().getAfterStateFingerprint());
        assertEquals(1, result.operation().getAttemptCount());
        assertEquals("INSUFFICIENT_EVIDENCE", result.operation().getLastFailureCategory());
    }

    @Test
    void staleExecutionIsCancelledWithoutChangingEitherService() {
        var repository = mock(ReconciliationOperationRepository.class);
        var service = new ReconciliationOperationService(repository);
        var operation = approvedOperation();
        when(repository.findByIdForUpdate(operation.getId())).thenReturn(Optional.of(operation));
        when(repository.save(any())).thenAnswer(call -> call.getArgument(0));

        var result = service.execute(operation.getId(), "changed-state", 12L);

        assertTrue(result.stale());
        assertEquals(ReconciliationOperation.CANCELLED, result.operation().getExecutionState());
        assertEquals("STATE_CHANGED_BEFORE_EXECUTION", result.operation().getLastFailureCategory());
        assertNull(result.operation().getAfterStateFingerprint());
    }

    @Test
    void proposerCannotApproveOwnProposal() {
        var repository = mock(ReconciliationOperationRepository.class);
        var service = new ReconciliationOperationService(repository);
        var operation = approvedOperation();
        operation.setExecutionState(ReconciliationOperation.PROPOSED);
        operation.setApprovingAdminId(null);
        operation.setApprovedAt(null);
        when(repository.findByIdForUpdate(operation.getId())).thenReturn(Optional.of(operation));

        assertThrows(ResponseStatusException.class,
                () -> service.approve(operation.getId(), "before-fingerprint", 10L));
        verify(repository, never()).save(any());
    }

    @Test
    void staleApprovalIsPersistedAsCancelled() {
        var repository = mock(ReconciliationOperationRepository.class);
        var service = new ReconciliationOperationService(repository);
        var operation = approvedOperation();
        operation.setExecutionState(ReconciliationOperation.PROPOSED);
        operation.setApprovingAdminId(null);
        operation.setApprovedAt(null);
        when(repository.findByIdForUpdate(operation.getId())).thenReturn(Optional.of(operation));
        when(repository.save(any())).thenAnswer(call -> call.getArgument(0));

        var result = service.approve(operation.getId(), "changed-preview", 12L);

        assertTrue(result.stale());
        assertEquals(ReconciliationOperation.CANCELLED, result.operation().getExecutionState());
        assertEquals(12L, result.operation().getCancelledBy());
        assertEquals("PREVIEW_STALE", result.operation().getLastFailureCategory());
        assertNull(result.operation().getApprovingAdminId());
    }

    @Test
    void repeatedApprovalIsIdempotentWhilePreviewRemainsCurrent() {
        var repository = mock(ReconciliationOperationRepository.class);
        var service = new ReconciliationOperationService(repository);
        var operation = approvedOperation();
        when(repository.findByIdForUpdate(operation.getId())).thenReturn(Optional.of(operation));

        var result = service.approve(operation.getId(), "before-fingerprint", 12L);

        assertFalse(result.stale());
        assertEquals(ReconciliationOperation.APPROVED, result.operation().getExecutionState());
        assertEquals(11L, result.operation().getApprovingAdminId());
        verify(repository, never()).save(any());
    }

    @Test
    void proposerCannotReplayApprovalAfterASecondAdminApproved() {
        var repository = mock(ReconciliationOperationRepository.class);
        var service = new ReconciliationOperationService(repository);
        var operation = approvedOperation();
        when(repository.findByIdForUpdate(operation.getId())).thenReturn(Optional.of(operation));

        var error = assertThrows(ResponseStatusException.class,
                () -> service.approve(operation.getId(), "before-fingerprint", 10L));

        assertEquals(403, error.getStatusCode().value());
        verify(repository, never()).save(any());
    }

    @Test
    void repeatedApprovalAfterStateChangeCancelsTheStaleApproval() {
        var repository = mock(ReconciliationOperationRepository.class);
        var service = new ReconciliationOperationService(repository);
        var operation = approvedOperation();
        when(repository.findByIdForUpdate(operation.getId())).thenReturn(Optional.of(operation));
        when(repository.save(any())).thenAnswer(call -> call.getArgument(0));

        var result = service.approve(operation.getId(), "changed-preview", 12L);

        assertTrue(result.stale());
        assertEquals(ReconciliationOperation.CANCELLED, result.operation().getExecutionState());
        assertEquals("STATE_CHANGED_AFTER_APPROVAL", result.operation().getLastFailureCategory());
        assertEquals(12L, result.operation().getCancelledBy());
        verify(repository).save(operation);
    }

    @Test
    void proposalRetryWithSameIdempotencyKeyReturnsExistingOperation() {
        var repository = mock(ReconciliationOperationRepository.class);
        var service = new ReconciliationOperationService(repository);
        var existing = approvedOperation();
        existing.setIdempotencyKey("recovery:123e4567-e89b-42d3-a456-426614174000");
        existing.setExecutionState(ReconciliationOperation.PROPOSED);
        existing.setReason("review discrepancy");
        when(repository.findByIdempotencyKey(existing.getIdempotencyKey())).thenReturn(Optional.of(existing));
        var preview = new com.smartservice.backend.controller.RecoveryController.ReconciliationPreview(1L,
                new com.smartservice.backend.controller.RecoveryController.JavaState("ASSIGNED", 1L),
                null, java.util.List.of(), "CONFLICTING_ASSIGNMENT_DECISION", "MANUAL_REVIEW_REQUIRED",
                "Customer Support", "review", "before-fingerprint", false);

        var result = service.propose(preview, "review discrepancy", "123e4567-e89b-42d3-a456-426614174000", 10L);

        assertSame(existing, result);
        verify(repository, never()).save(any());
    }

    @Test
    void blockedOperationCannotBeApprovedAgain() {
        var repository = mock(ReconciliationOperationRepository.class);
        var service = new ReconciliationOperationService(repository);
        var operation = approvedOperation();
        operation.setExecutionState(ReconciliationOperation.BLOCKED_MANUAL);
        when(repository.findByIdForUpdate(operation.getId())).thenReturn(Optional.of(operation));

        assertThrows(ResponseStatusException.class,
                () -> service.approve(operation.getId(), "before-fingerprint", 12L));
        verify(repository, never()).save(any());
    }

    private ReconciliationOperation approvedOperation() {
        var operation = new ReconciliationOperation();
        operation.setId(UUID.randomUUID());
        operation.setComplaintId(1L);
        operation.setCompensationType(ReconciliationOperation.BLOCKED_ACTION);
        operation.setExecutionState(ReconciliationOperation.APPROVED);
        operation.setRequestingAdminId(10L);
        operation.setApprovingAdminId(11L);
        operation.setApprovedAt(Instant.now());
        operation.setBeforeStateFingerprint("before-fingerprint");
        operation.setPreviewFingerprint("before-fingerprint");
        operation.setIdempotencyKey("recovery:test-key");
        operation.setCreatedAt(Instant.now());
        operation.setUpdatedAt(Instant.now());
        return operation;
    }
}
