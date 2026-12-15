package com.smartservice.backend.service;

import com.smartservice.backend.entity.Complaint;
import com.smartservice.backend.entity.ComplaintStatus;
import com.smartservice.backend.entity.OutboxEvent;
import com.smartservice.backend.entity.Priority;
import com.smartservice.backend.entity.Role;
import com.smartservice.backend.entity.User;
import com.smartservice.backend.repository.ComplaintRepository;
import com.smartservice.backend.repository.OutboxEventRepository;
import org.junit.jupiter.api.Test;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.argThat;

class ComplaintOutboxServiceTest {
    @Test
    void deadDesiredAssignmentBlocksAutomaticReconciliationUntilAnAdminRetriesIt() {
        ComplaintRepository complaints = mock(ComplaintRepository.class);
        OutboxEventRepository events = mock(OutboxEventRepository.class);
        when(events.existsByComplaintIdAndEventTypeAndStatusIn(eq(41L), eq(OutboxEvent.DESIRED_ASSIGNMENT),
                argThat(statuses -> statuses.contains(OutboxEvent.DEAD)))).thenReturn(true);
        ComplaintOutboxService service = new ComplaintOutboxService(complaints, events);

        assertTrue(service.hasPendingAssignmentEvent(41L));
        verify(events).existsByComplaintIdAndEventTypeAndStatusIn(eq(41L), eq(OutboxEvent.DESIRED_ASSIGNMENT),
                argThat(statuses -> statuses.contains(OutboxEvent.DEAD)));
    }

    @Test
    void transitionPersistsTheEventWithTheSameAggregateVersionAndIdempotencyKey() {
        ComplaintRepository complaints = mock(ComplaintRepository.class);
        OutboxEventRepository events = mock(OutboxEventRepository.class);
        User owner = new User("Owner", "owner@example.test", "hash", Role.USER);
        Complaint complaint = new Complaint("title", "description", "Account", Priority.LOW, owner);
        complaint.setId(41L);
        complaint.setStatus(ComplaintStatus.IN_PROGRESS);
        complaint.setAggregateVersion(2L);
        when(complaints.findByIdForUpdate(41L)).thenReturn(Optional.of(complaint));
        when(events.save(any(OutboxEvent.class))).thenAnswer(invocation -> invocation.getArgument(0));
        ComplaintOutboxService service = new ComplaintOutboxService(complaints, events);

        UUID eventId = service.transition(41L, ComplaintStatus.IN_PROGRESS, ComplaintStatus.RESOLVED,
                OutboxEvent.LIFECYCLE, Map.of("status", "RESOLVED", "idempotencyKey", "complaint-41-resolve-v3"));

        var captor = org.mockito.ArgumentCaptor.forClass(OutboxEvent.class);
        verify(events).save(captor.capture());
        OutboxEvent event = captor.getValue();
        assertEquals(eventId, event.getId());
        assertEquals(41L, event.getComplaintId());
        assertEquals(3L, event.getAggregateVersion());
        assertEquals(OutboxEvent.LIFECYCLE, event.getEventType());
        assertEquals("complaint-41-resolve-v3", event.getIdempotencyKey());
        assertEquals(ComplaintStatus.RESOLVED, complaint.getStatus());
    }
}
