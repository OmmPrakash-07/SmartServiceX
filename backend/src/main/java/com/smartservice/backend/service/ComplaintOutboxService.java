package com.smartservice.backend.service;

import com.smartservice.backend.dto.ComplaintClassificationResponseDTO;
import com.smartservice.backend.entity.Complaint;
import com.smartservice.backend.entity.ComplaintStatus;
import com.smartservice.backend.entity.OutboxEvent;
import com.smartservice.backend.entity.Priority;
import com.smartservice.backend.entity.User;
import com.smartservice.backend.repository.ComplaintRepository;
import com.smartservice.backend.repository.OutboxEventRepository;
import org.springframework.stereotype.Service;
import org.springframework.data.domain.PageRequest;
import org.springframework.transaction.annotation.Transactional;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Service
public class ComplaintOutboxService {
    private final ComplaintRepository complaints;
    private final OutboxEventRepository events;
    public ComplaintOutboxService(ComplaintRepository complaints, OutboxEventRepository events) {
        this.complaints = complaints;
        this.events = events;
    }

    @Transactional
    public CreatedComplaint create(User user, String title, String description,
            ComplaintClassificationResponseDTO classification, String idempotencyKey, String department) {
        Complaint complaint = new Complaint(title, description, classification.getCategory(),
                Priority.valueOf(classification.getPriority().toUpperCase(java.util.Locale.ROOT)), user);
        complaint.setStatus(ComplaintStatus.OPEN);
        complaint.setIdempotencyKey(idempotencyKey);
        complaint.setAggregateVersion(1L);
        complaint = complaints.saveAndFlush(complaint);
        String key = idempotencyKey == null || idempotencyKey.isBlank() ? UUID.randomUUID().toString() : idempotencyKey;
        OutboxEvent event = events.save(new OutboxEvent(complaint.getId(), OutboxEvent.DESIRED_ASSIGNMENT,
                complaint.getAggregateVersion(), Map.of("department", department, "status", "ASSIGNED"), key));
        return new CreatedComplaint(complaint.getId(), event.getId());
    }

    @Transactional
    public Optional<UUID> ensureAssignmentEvent(Complaint complaint, String department) {
        if (events.existsByComplaintIdAndEventTypeAndAggregateVersion(complaint.getId(), OutboxEvent.DESIRED_ASSIGNMENT, complaint.getAggregateVersion())) {
            return events.findByComplaintIdAndEventTypeAndAggregateVersion(complaint.getId(), OutboxEvent.DESIRED_ASSIGNMENT, complaint.getAggregateVersion()).map(OutboxEvent::getId);
        }
        return Optional.of(events.save(new OutboxEvent(complaint.getId(), OutboxEvent.DESIRED_ASSIGNMENT, complaint.getAggregateVersion(), Map.of("department", department, "status", "ASSIGNED"))).getId());
    }

    @Transactional
    public UUID transition(Long complaintId, ComplaintStatus expectedStatus, ComplaintStatus targetStatus,
            String eventType, Map<String, String> payload) {
        Complaint complaint = complaints.findByIdForUpdate(complaintId)
                .orElseThrow(() -> new IllegalArgumentException("Complaint not found"));
        if (complaint.getStatus() != expectedStatus) {
            if (complaint.getStatus() == targetStatus) {
                return events.findByComplaintIdAndEventTypeAndAggregateVersion(complaintId, eventType, complaint.getAggregateVersion())
                        .map(OutboxEvent::getId).orElseThrow(() -> new IllegalArgumentException("Transition already applied"));
            }
            throw new IllegalArgumentException("Complaint lifecycle changed; reload and retry");
        }
        long nextVersion = complaint.getAggregateVersion() + 1;
        complaint.setStatus(targetStatus);
        complaint.setAggregateVersion(nextVersion);
        return events.save(new OutboxEvent(complaintId, eventType, nextVersion, payload,
                payload.getOrDefault("idempotencyKey", UUID.randomUUID().toString()))).getId();
    }

    @Transactional(readOnly = true)
    public Complaint getComplaint(Long complaintId) { return complaints.findByIdWithUser(complaintId).orElseThrow(); }

    @Transactional(readOnly = true)
    public OutboxEvent getEvent(UUID eventId) { return events.findById(eventId).orElseThrow(); }

    @Transactional
    public java.util.List<OutboxEvent> claimReadyBatch(int limit, Instant leaseUntil) {
        var batch = events.claimReadyBatch(limit);
        for (OutboxEvent event : batch) {
            event.setStatus(OutboxEvent.PROCESSING);
            event.setClaimedUntil(leaseUntil);
        }
        return batch;
    }

    @Transactional
    public Optional<OutboxEvent> claimReadyEvent(UUID eventId, Instant leaseUntil) {
        return events.claimReadyEvent(eventId).map(event -> {
            event.setStatus(OutboxEvent.PROCESSING);
            event.setClaimedUntil(leaseUntil);
            return event;
        });
    }

    @Transactional
    public void complete(UUID eventId, boolean assignmentCreated) {
        OutboxEvent event = events.findById(eventId).orElseThrow();
        if (OutboxEvent.COMPLETED.equals(event.getStatus())) return;
        event.setStatus(OutboxEvent.COMPLETED);
        event.setClaimedUntil(null);
        event.setFailureReason(null);
        event.setProcessedAt(Instant.now());
        if (assignmentCreated) {
            complaints.findById(event.getComplaintId()).ifPresent(complaint -> {
                if (complaint.getAggregateVersion() == event.getAggregateVersion() && complaint.getStatus() == ComplaintStatus.OPEN) {
                    complaint.setStatus(ComplaintStatus.ASSIGNED);
                    complaint.setUpdatedAt(java.time.LocalDateTime.now());
                }
            });
        }
    }

    @Transactional
    public void fail(UUID eventId, String reason, int maxAttempts, Instant nextAttemptAt) {
        OutboxEvent event = events.findById(eventId).orElseThrow();
        int attempts = event.getAttempts() + 1;
        event.setAttempts(attempts);
        event.setFailureReason(reason.length() > 1000 ? reason.substring(0, 1000) : reason);
        event.setClaimedUntil(null);
        event.setNextAttemptAt(nextAttemptAt);
        event.setStatus(attempts >= maxAttempts ? OutboxEvent.DEAD : OutboxEvent.PENDING);
    }

    @Transactional
    public Optional<UUID> queueAssignmentReconciliation(Complaint complaint, String department) {
        String eventType = OutboxEvent.DESIRED_ASSIGNMENT;
        if (events.existsByComplaintIdAndEventTypeAndAggregateVersion(complaint.getId(), eventType, complaint.getAggregateVersion())) return Optional.empty();
        return Optional.of(events.save(new OutboxEvent(complaint.getId(), eventType, complaint.getAggregateVersion(), Map.of("department", department))).getId());
    }

    @Transactional(readOnly = true)
    public java.util.List<Complaint> findComplaintsForReconciliation() {
        var open = new java.util.ArrayList<>(complaints.findByStatus(ComplaintStatus.OPEN));
        var assigned = complaints.findByStatus(ComplaintStatus.ASSIGNED);
        open.addAll(assigned);
        return open;
    }

    @Transactional(readOnly = true)
    public boolean hasPendingAssignmentEvent(Long complaintId) {
        // A DEAD assignment is an explicit quarantine state. Auto-reconciliation must not
        // silently create replacement work and bypass the required administrator review.
        return events.existsByComplaintIdAndEventTypeAndStatusIn(complaintId, OutboxEvent.DESIRED_ASSIGNMENT,
                java.util.List.of(OutboxEvent.PENDING, OutboxEvent.PROCESSING, OutboxEvent.DEAD));
    }

    @Transactional
    public void reconcileAssignmentFound(Long complaintId, long version) {
        complaints.findById(complaintId).ifPresent(complaint -> {
            if (complaint.getAggregateVersion() == version && complaint.getStatus() == ComplaintStatus.OPEN) {
                complaint.setStatus(ComplaintStatus.ASSIGNED);
                complaint.setUpdatedAt(java.time.LocalDateTime.now());
            }
        });
    }

    @Transactional(readOnly = true)
    public java.util.List<OutboxEvent> listDeadEvents() {
        return events.findByStatusOrderByCreatedAtAsc(OutboxEvent.DEAD, PageRequest.of(0, 100));
    }

    @Transactional
    public void retryDeadEvent(UUID eventId) {
        OutboxEvent event = events.findById(eventId).orElseThrow(() -> new IllegalArgumentException("Outbox event not found"));
        if (!OutboxEvent.DEAD.equals(event.getStatus())) throw new IllegalArgumentException("Only permanently failed events can be retried");
        event.setStatus(OutboxEvent.PENDING);
        event.setAttempts(0);
        event.setFailureReason(null);
        event.setClaimedUntil(null);
        event.setNextAttemptAt(Instant.now());
        event.setProcessedAt(null);
    }

    public record CreatedComplaint(Long complaintId, UUID eventId) {}
}
