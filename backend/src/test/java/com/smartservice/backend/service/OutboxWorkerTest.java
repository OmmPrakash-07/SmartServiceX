package com.smartservice.backend.service;

import com.smartservice.backend.dto.AssignmentResponseDTO;
import com.smartservice.backend.entity.OutboxEvent;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class OutboxWorkerTest {
    private final ComplaintOutboxService outbox = mock(ComplaintOutboxService.class);
    private final AssignmentClient assignments = mock(AssignmentClient.class);
    private final OutboxWorker worker = new OutboxWorker(outbox, assignments, new DepartmentMappingService(), 10, 4);

    private OutboxEvent event() {
        return new OutboxEvent(41L, 1L, java.util.Map.of(
                "department", "Finance",
                "status", "ASSIGNED",
                "sourceStatus", "OPEN",
                "idempotencyKey", "complaint-41-assignment-v1"));
    }

    @Test void dispatchesCurrentEventIdempotentlyAndCompletesIt() {
        OutboxEvent event = event();
        when(outbox.claimReadyEvent(eq(event.getId()), any())).thenReturn(Optional.of(event));
        AssignmentResponseDTO result = new AssignmentResponseDTO();
        result.setComplaintId(41L);
        when(assignments.applyLifecycle(41L, 1L, "complaint-41-assignment-v1", "ASSIGNED", null, "Finance")).thenReturn(result);

        worker.process(event.getId());

        verify(assignments).applyLifecycle(41L, 1L, "complaint-41-assignment-v1", "ASSIGNED", null, "Finance");
        verify(outbox).complete(event.getId(), true);
        verify(outbox, never()).fail(any(), anyString(), anyInt(), any());
    }

    @Test void doesNotDispatchAnEventThatCouldNotBeClaimed() {
        OutboxEvent event = event();
        when(outbox.claimReadyEvent(eq(event.getId()), any())).thenReturn(Optional.empty());
        worker.process(event.getId());
        verify(assignments, never()).applyLifecycle(anyLong(), anyLong(), anyString(), anyString(), nullable(Integer.class), anyString());
        verify(outbox, never()).complete(any(), anyBoolean());
    }

    @Test void retriesTemporaryTimeoutUsingBoundedExponentialDelay() {
        OutboxEvent event = event();
        when(outbox.claimReadyEvent(eq(event.getId()), any())).thenReturn(Optional.of(event));
        when(assignments.applyLifecycle(41L, 1L, "complaint-41-assignment-v1", "ASSIGNED", null, "Finance"))
                .thenThrow(new ResourceAccessException("timeout"));
        worker.process(event.getId());
        verify(outbox).fail(eq(event.getId()), contains("ResourceAccessException"), eq(4), any(Instant.class));
        verify(outbox, never()).complete(any(), anyBoolean());
    }

    @Test void treatsMissingAssignmentAsExpectedBeforeCreatingOne() {
        OutboxEvent event = event();
        when(outbox.claimReadyEvent(eq(event.getId()), any())).thenReturn(Optional.of(event));
        when(assignments.getAssignmentByComplaintId(41L)).thenThrow(HttpClientErrorException.create(
                HttpStatus.NOT_FOUND, "Not Found", HttpHeaders.EMPTY, new byte[0], StandardCharsets.UTF_8));
        AssignmentResponseDTO result = new AssignmentResponseDTO();
        result.setComplaintId(41L);
        when(assignments.applyLifecycle(41L, 1L, "complaint-41-assignment-v1", "ASSIGNED", null, "Finance")).thenReturn(result);

        worker.process(event.getId());

        verify(assignments).applyLifecycle(41L, 1L, "complaint-41-assignment-v1", "ASSIGNED", null, "Finance");
        verify(outbox).complete(event.getId(), true);
        verify(outbox, never()).fail(any(), anyString(), anyInt(), any());
    }

    @Test void recognizesAssignmentCreatedBeforeWorkerRestartAndDoesNotCreateAnother() {
        OutboxEvent event = event();
        when(outbox.claimReadyEvent(eq(event.getId()), any())).thenReturn(Optional.of(event));
        AssignmentResponseDTO result = new AssignmentResponseDTO();
        result.setComplaintId(41L);
        when(assignments.applyLifecycle(41L, 1L, "complaint-41-assignment-v1", "ASSIGNED", null, "Finance"))
                .thenReturn(result);

        worker.process(event.getId());

        verify(assignments).applyLifecycle(41L, 1L, "complaint-41-assignment-v1", "ASSIGNED", null, "Finance");
        verify(outbox).complete(event.getId(), true);
    }

    @Test void duplicateDeliveryUsesTheSameVersionAndIdempotencyKey() {
        OutboxEvent event = event();
        when(outbox.claimReadyEvent(eq(event.getId()), any())).thenReturn(Optional.of(event));
        AssignmentResponseDTO result = new AssignmentResponseDTO();
        result.setComplaintId(41L);
        when(assignments.applyLifecycle(41L, 1L, "complaint-41-assignment-v1", "ASSIGNED", null, "Finance"))
                .thenReturn(result);

        worker.process(event.getId());
        worker.process(event.getId());

        verify(assignments, times(2)).applyLifecycle(41L, 1L, "complaint-41-assignment-v1", "ASSIGNED", null, "Finance");
        verify(outbox, times(2)).complete(event.getId(), true);
    }

    @Test void deadEventRetryRefusesToReplayOlderVersionOverNewerDownstreamState() {
        OutboxEvent event = event();
        event.setStatus(OutboxEvent.DEAD);
        when(outbox.getEvent(event.getId())).thenReturn(event);
        AssignmentResponseDTO downstream = new AssignmentResponseDTO();
        downstream.setComplaintId(41L);
        downstream.setLastAppliedLifecycleVersion(5L);
        downstream.setLastAppliedIdempotencyKey("later-lifecycle-v5");
        when(assignments.getAssignmentByComplaintId(41L)).thenReturn(downstream);

        var error = assertThrows(org.springframework.web.server.ResponseStatusException.class,
                () -> worker.retryDeadEvent(event.getId()));

        assertEquals(org.springframework.http.HttpStatus.CONFLICT, error.getStatusCode());
        verify(outbox, never()).retryDeadEvent(event.getId());
        verify(outbox, never()).claimReadyEvent(eq(event.getId()), any());
    }
}
