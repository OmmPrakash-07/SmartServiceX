package com.smartservice.backend.service;

import com.smartservice.backend.entity.ComplaintStatus;
import com.smartservice.backend.entity.OutboxEvent;
import com.smartservice.backend.dto.AssignmentResponseDTO;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.RestClientResponseException;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

@Component
public class OutboxWorker {
    private static final Logger log = LoggerFactory.getLogger(OutboxWorker.class);
    private final ComplaintOutboxService outbox;
    private final AssignmentClient assignments;
    private final DepartmentMappingService departments;
    private final int batchSize;
    private final int maxAttempts;

    public OutboxWorker(ComplaintOutboxService outbox, AssignmentClient assignments,
            DepartmentMappingService departments,
            @Value("${outbox.batch-size:10}") int batchSize,
            @Value("${outbox.max-attempts:12}") int maxAttempts) {
        this.outbox = outbox;
        this.assignments = assignments;
        this.departments = departments;
        this.batchSize = Math.max(1, Math.min(batchSize, 100));
        this.maxAttempts = Math.max(1, maxAttempts);
    }

    @Scheduled(fixedDelayString = "${outbox.poll-delay-ms:1000}", initialDelayString = "${outbox.initial-delay-ms:1000}")
    public void poll() {
        processBatch();
    }

    @Scheduled(fixedDelayString = "${outbox.reconcile-delay-ms:30000}", initialDelayString = "${outbox.initial-delay-ms:1000}")
    public void reconcileSchedule() { reconcile(); }

    public int processBatch() {
        var events = outbox.claimReadyBatch(batchSize, Instant.now().plus(Duration.ofMinutes(2)));
        for (OutboxEvent event : events) process(event);
        return events.size();
    }

    public void process(UUID eventId) {
        outbox.claimReadyEvent(eventId, Instant.now().plus(Duration.ofMinutes(2))).ifPresent(this::process);
    }

    public void retryDeadEvent(UUID eventId) {
        OutboxEvent event = outbox.getEvent(eventId);
        if (!OutboxEvent.DEAD.equals(event.getStatus())) {
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.CONFLICT, "Only dead events can be retried");
        }
        AssignmentResponseDTO current;
        try {
            current = assignments.getAssignmentByComplaintId(event.getComplaintId());
        } catch (RestClientResponseException response) {
            if (response.getStatusCode().value() != 404) throw response;
            current = null;
        }
        if (current != null && current.getLastAppliedLifecycleVersion() >= event.getAggregateVersion()) {
            if (current.getLastAppliedLifecycleVersion() > event.getAggregateVersion()) {
                throw new org.springframework.web.server.ResponseStatusException(
                        org.springframework.http.HttpStatus.CONFLICT,
                        "Event is older than the downstream assignment version; manual reconciliation is required");
            }
            if (!event.getIdempotencyKey().equals(current.getLastAppliedIdempotencyKey())) {
                throw new org.springframework.web.server.ResponseStatusException(
                        org.springframework.http.HttpStatus.CONFLICT,
                        "Lifecycle version belongs to a different downstream command");
            }
        }
        outbox.retryDeadEvent(eventId);
        process(eventId);
    }

    private void process(OutboxEvent event) {
        try {
            Map<String, String> payload = event.getPayload();
            String commandKey = event.getId().toString();
            var assignment = assignments.applyLifecycle(event.getComplaintId(), event.getAggregateVersion(),
                    event.getIdempotencyKey() == null ? commandKey : event.getIdempotencyKey(), payload.getOrDefault("status", "ASSIGNED"),
                    payload.containsKey("employeeId") ? Integer.valueOf(payload.get("employeeId")) : null,
                    payload.get("department"));
            if (assignment == null || !event.getComplaintId().equals(assignment.getComplaintId())) throw new IllegalStateException("Assignment service returned an invalid assignment response");
            if (OutboxEvent.LIFECYCLE.equals(event.getEventType())) {
                outbox.complete(event.getId(), false);
                log.info("outbox_event_completed eventId={} complaintId={} attempts={}", event.getId(), event.getComplaintId(), event.getAttempts());
                return;
            }
            outbox.complete(event.getId(), "ASSIGNED".equals(payload.getOrDefault("status", "ASSIGNED"))
                    && "OPEN".equals(payload.getOrDefault("sourceStatus", "OPEN")));
            log.info("outbox_event_completed eventId={} complaintId={} attempts={}", event.getId(), event.getComplaintId(), event.getAttempts());
        } catch (Exception exception) {
            int attempt = event.getAttempts() + 1;
            String reason = failureReason(exception);
            long delaySeconds = Math.min(3600, 2L << Math.min(attempt - 1, 10));
            // Stable event-specific jitter spreads retries without making schedules non-repeatable in tests.
            long jitter = Math.floorMod(event.getId().hashCode() + attempt * 31L, Math.max(1, delaySeconds / 4));
            outbox.fail(event.getId(), reason, maxAttempts, Instant.now().plusSeconds(delaySeconds + jitter));
            if (attempt >= maxAttempts) {
                log.error("outbox_event_dead eventId={} complaintId={} attempts={} reason={}", event.getId(), event.getComplaintId(), attempt, reason);
            } else {
                log.warn("outbox_event_retry eventId={} complaintId={} attempt={} retryInSeconds={} reason={}", event.getId(), event.getComplaintId(), attempt, delaySeconds + jitter, reason);
            }
        }
    }

    private String failureReason(Exception exception) {
        if (exception instanceof HttpStatusCodeException http) return "Assignment service HTTP " + http.getStatusCode().value();
        if (exception instanceof RestClientResponseException response) return "Assignment service HTTP " + response.getStatusCode().value();
        if (exception instanceof java.net.SocketTimeoutException) return "Assignment service timeout";
        return "Assignment processing failed: " + exception.getClass().getSimpleName();
    }

    public void reconcile() {
        for (var complaint : outbox.findComplaintsForReconciliation()) {
            try {
                var assignment = assignments.getAssignmentByComplaintId(complaint.getId());
                if (assignment != null && assignment.getComplaintId() != null && assignment.getComplaintId().equals(complaint.getId())) {
                    outbox.reconcileAssignmentFound(complaint.getId(), complaint.getAggregateVersion());
                    continue;
                }
            } catch (Exception ignored) {
                // Not-found is expected before assignment; all other failures are retried by the next pass/outbox worker.
                if (!(ignored instanceof RestClientResponseException response && response.getStatusCode().value() == 404)) {
                    log.warn("complaint_reconciliation_read_failed complaintId={} reason={}", complaint.getId(), failureReason(ignored));
                    continue;
                }
            }
            if (!outbox.hasPendingAssignmentEvent(complaint.getId())) {
                String department = departments.getDepartment(complaint.getCategory());
                // A missing assignment for an already assigned complaint is an explicit repair event.
                outbox.queueAssignmentReconciliation(complaint, department);
                log.info("complaint_reconciliation_queued complaintId={} eventType={}", complaint.getId(), OutboxEvent.RECONCILE_ASSIGNMENT);
            }
        }
    }
}
