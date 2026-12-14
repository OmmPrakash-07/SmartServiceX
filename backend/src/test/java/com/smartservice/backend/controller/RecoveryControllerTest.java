package com.smartservice.backend.controller;

import com.smartservice.backend.dto.AssignmentResponseDTO;
import com.smartservice.backend.entity.Complaint;
import com.smartservice.backend.entity.ComplaintStatus;
import com.smartservice.backend.entity.OutboxEvent;
import com.smartservice.backend.repository.OutboxEventRepository;
import com.smartservice.backend.service.AssignmentClient;
import com.smartservice.backend.service.ComplaintOutboxService;
import com.smartservice.backend.service.ReconciliationOperationService;
import com.smartservice.backend.service.OutboxWorker;
import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class RecoveryControllerTest {
    @Test
    void previewShowsMismatchWithoutReturningRawIdempotencyKeysOrMutatingState() {
        var outbox = mock(ComplaintOutboxService.class);
        var worker = mock(OutboxWorker.class);
        var events = mock(OutboxEventRepository.class);
        var assignments = mock(AssignmentClient.class);
        var repairOperations = mock(ReconciliationOperationService.class);
        var complaint = new Complaint();
        complaint.setId(1L);
        complaint.setStatus(ComplaintStatus.ASSIGNED);
        complaint.setAggregateVersion(1L);
        when(outbox.getComplaint(1L)).thenReturn(complaint);
        var event = new OutboxEvent(1L, OutboxEvent.DESIRED_ASSIGNMENT, 1L,
                Map.of("department", "Customer Support", "status", "ASSIGNED"), "old-command-secret");
        event.setStatus(OutboxEvent.DEAD);
        when(events.findByComplaintIdOrderByAggregateVersionAscCreatedAtAsc(1L)).thenReturn(List.of(event));
        var employee = new AssignmentResponseDTO.EmployeeResponseDTO();
        employee.setDepartment("Finance");
        var assignment = new AssignmentResponseDTO();
        assignment.setId(40L);
        assignment.setComplaintId(1L);
        assignment.setStatus("IN_PROGRESS");
        assignment.setLastAppliedLifecycleVersion(5L);
        assignment.setLastAppliedIdempotencyKey("phase5-complaint-1-v5");
        assignment.setLastAppliedCommand("REOPENED");
        assignment.setEmployeeId(7);
        assignment.setEmployee(employee);
        when(assignments.getAssignmentByComplaintId(1L)).thenReturn(assignment);

        var response = new RecoveryController(outbox, worker, events, assignments, repairOperations).preview(1L);

        assertEquals("CONFLICTING_ASSIGNMENT_DECISION", response.getBody().diagnosis());
        assertEquals("MANUAL_REVIEW_REQUIRED", response.getBody().proposal());
        assertFalse(response.getBody().repairAllowed());
        assertEquals("Finance", response.getBody().assignmentState().department());
        assertEquals("Customer Support", response.getBody().requestedDepartment());
        assertNotEquals("old-command-secret", response.getBody().eventHistory().getFirst().idempotencyKeyFingerprint());
        verifyNoInteractions(worker);
        verifyNoInteractions(repairOperations);
        verify(outbox, never()).transition(any(), any(), any(), any(), any());
    }
}
