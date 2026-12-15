package com.smartservice.backend.controller;

import com.smartservice.backend.entity.OutboxEvent;
import com.smartservice.backend.entity.Complaint;
import com.smartservice.backend.dto.AssignmentResponseDTO;
import com.smartservice.backend.repository.OutboxEventRepository;
import com.smartservice.backend.service.ComplaintOutboxService;
import com.smartservice.backend.service.AssignmentClient;
import com.smartservice.backend.service.ReconciliationOperationService;
import com.smartservice.backend.entity.ReconciliationOperation;
import com.smartservice.backend.security.UserPrincipal;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.security.core.Authentication;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import org.springframework.web.client.RestClientResponseException;

@RestController
@RequestMapping("/api/admin/recovery/events")
@PreAuthorize("hasRole('ADMIN')")
public class RecoveryController {
    private final ComplaintOutboxService outbox;
    private final com.smartservice.backend.service.OutboxWorker worker;
    private final OutboxEventRepository events;
    private final AssignmentClient assignments;
    private final ReconciliationOperationService repairOperations;

    public RecoveryController(ComplaintOutboxService outbox, com.smartservice.backend.service.OutboxWorker worker,
            OutboxEventRepository events, AssignmentClient assignments,
            ReconciliationOperationService repairOperations) {
        this.outbox = outbox;
        this.worker = worker;
        this.events = events;
        this.assignments = assignments;
        this.repairOperations = repairOperations;
    }

    @GetMapping("/dead")
    public ResponseEntity<List<DeadEventDTO>> deadEvents() {
        return ResponseEntity.ok(outbox.listDeadEvents().stream().map(DeadEventDTO::from).toList());
    }

    @PostMapping("/{eventId}/retry")
    public ResponseEntity<Void> retry(@PathVariable UUID eventId) {
        worker.retryDeadEvent(eventId);
        return ResponseEntity.accepted().build();
    }

    /** Read-only, side-by-side state inspection. It deliberately does not enqueue or mutate either service. */
    @GetMapping("/complaints/{complaintId}/preview")
    public ResponseEntity<ReconciliationPreview> preview(@PathVariable Long complaintId) {
        return ResponseEntity.ok(readPreview(complaintId));
    }

    private ReconciliationPreview readPreview(Long complaintId) {
        Complaint complaint = outbox.getComplaint(complaintId);
        AssignmentResponseDTO assignment = null;
        try {
            assignment = assignments.getAssignmentByComplaintId(complaintId);
        } catch (RestClientResponseException response) {
            if (response.getStatusCode().value() != 404) throw response;
        }
        var history = events.findByComplaintIdOrderByAggregateVersionAscCreatedAtAsc(complaintId);
        String requestedDepartment = history.stream()
                .filter(e -> OutboxEvent.DESIRED_ASSIGNMENT.equals(e.getEventType()))
                .reduce((first, last) -> last).map(e -> e.getPayload().get("department")).orElse(null);
        AssignmentResponseDTO currentAssignment = assignment;
        boolean eventKeyMatches = currentAssignment != null && history.stream().anyMatch(e ->
                e.getAggregateVersion() == currentAssignment.getLastAppliedLifecycleVersion()
                && e.getIdempotencyKey().equals(currentAssignment.getLastAppliedIdempotencyKey()));
        boolean departmentMatches = assignment == null || assignment.getEmployee() == null
                || requestedDepartment == null || requestedDepartment.equalsIgnoreCase(assignment.getEmployee().getDepartment());
        boolean versionAligned = assignment != null && complaint.getAggregateVersion() == assignment.getLastAppliedLifecycleVersion();
        boolean allHistoryTerminal = history.stream().allMatch(e -> OutboxEvent.COMPLETED.equals(e.getStatus()));
        String diagnosis = assignment == null ? "DOWNSTREAM_ASSIGNMENT_MISSING"
                : !departmentMatches ? "CONFLICTING_ASSIGNMENT_DECISION"
                : !eventKeyMatches ? "UNMATCHED_DOWNSTREAM_COMMAND"
                : !versionAligned ? "LIFECYCLE_VERSION_DIVERGENCE"
                : !allHistoryTerminal ? "UNAPPLIED_OUTBOX_EVENT"
                : "CONSISTENT";
        String proposal = "CONSISTENT".equals(diagnosis) ? "NO_REPAIR_REQUIRED" : "MANUAL_REVIEW_REQUIRED";
        String reason = "CONSISTENT".equals(diagnosis)
                ? "The available Java and assignment state agree."
                : "Automatic repair is unsafe: event history does not prove the intended downstream effect and/or current assignment differs from the requested department. Review all history and make an explicit, version-guarded recovery decision.";
        var eventViews = history.stream().map(e -> new EventView(e.getId(), e.getAggregateVersion(), e.getEventType(),
                e.getStatus(), e.getAttempts(), keyFingerprint(e.getIdempotencyKey()), e.getPayload().get("department"),
                e.getFailureReason() != null)).toList();
        String fingerprint = fingerprint(complaint, assignment, eventViews);
        return new ReconciliationPreview(complaintId,
                new JavaState(complaint.getStatus().name(), complaint.getAggregateVersion()),
                assignment == null ? null : new DotNetState(assignment.getId(), assignment.getStatus(),
                        assignment.getLastAppliedLifecycleVersion(), assignment.getLastAppliedCommand(),
                        keyFingerprint(assignment.getLastAppliedIdempotencyKey()), assignment.getEmployeeId(),
                        assignment.getEmployee() == null ? null : assignment.getEmployee().getDepartment()),
                eventViews, diagnosis, proposal, requestedDepartment, reason, fingerprint, false);
    }

    @PostMapping("/complaints/{complaintId}/proposals")
    public ResponseEntity<OperationView> propose(@PathVariable Long complaintId,
            @Valid @RequestBody ProposalRequest request, Authentication authentication) {
        var current = readPreview(complaintId);
        requireFingerprint(request.previewFingerprint(), current.stateFingerprint());
        var operation = repairOperations.propose(current, request.reason(), request.idempotencyKey(), adminId(authentication));
        return ResponseEntity.status(HttpStatus.CREATED).body(OperationView.from(operation, keyFingerprint(operation.getIdempotencyKey())));
    }

    @PostMapping("/operations/{operationId}/approve")
    public ResponseEntity<OperationView> approve(@PathVariable UUID operationId, Authentication authentication) {
        var operation = repairOperations.get(operationId);
        var current = readPreview(operation.getComplaintId());
        var result = repairOperations.approve(operationId, current.stateFingerprint(), adminId(authentication));
        return ResponseEntity.status(result.stale() ? HttpStatus.CONFLICT : HttpStatus.OK)
                .body(OperationView.from(result.operation(), keyFingerprint(result.operation().getIdempotencyKey())));
    }

    @PostMapping("/operations/{operationId}/execute")
    public ResponseEntity<OperationView> execute(@PathVariable UUID operationId, Authentication authentication) {
        var operation = repairOperations.get(operationId);
        var current = readPreview(operation.getComplaintId());
        var result = repairOperations.execute(operationId, current.stateFingerprint(), adminId(authentication));
        return ResponseEntity.status(result.stale() ? HttpStatus.CONFLICT : HttpStatus.OK)
                .body(OperationView.from(result.operation(), keyFingerprint(result.operation().getIdempotencyKey())));
    }

    @PostMapping("/operations/{operationId}/cancel")
    public ResponseEntity<OperationView> cancel(@PathVariable UUID operationId, Authentication authentication) {
        var operation = repairOperations.cancel(operationId, adminId(authentication));
        return ResponseEntity.ok(OperationView.from(operation, keyFingerprint(operation.getIdempotencyKey())));
    }

    @GetMapping("/operations/{operationId}")
    public ResponseEntity<OperationView> operation(@PathVariable UUID operationId) {
        var operation = repairOperations.get(operationId);
        return ResponseEntity.ok(OperationView.from(operation, keyFingerprint(operation.getIdempotencyKey())));
    }

    @GetMapping("/complaints/{complaintId}/history")
    public ResponseEntity<List<OperationView>> history(@PathVariable Long complaintId) {
        return ResponseEntity.ok(repairOperations.history(complaintId).stream()
                .map(operation -> OperationView.from(operation, keyFingerprint(operation.getIdempotencyKey()))).toList());
    }

    private Long adminId(Authentication authentication) {
        if (authentication == null || !(authentication.getPrincipal() instanceof UserPrincipal principal)) {
            throw new org.springframework.security.access.AccessDeniedException("Admin identity unavailable");
        }
        return principal.userId();
    }

    private void requireFingerprint(String supplied, String expected) {
        if (!expected.equalsIgnoreCase(supplied)) {
            throw new org.springframework.web.server.ResponseStatusException(HttpStatus.CONFLICT,
                    "The preview changed; retrieve a new preview before proposing recovery");
        }
    }

    private String fingerprint(Complaint complaint, AssignmentResponseDTO assignment, List<EventView> history) {
        String source = complaint.getId() + "|" + complaint.getStatus() + "|" + complaint.getAggregateVersion() + "|"
                + (assignment == null ? "missing" : assignment.getId() + "|" + assignment.getStatus() + "|"
                + assignment.getLastAppliedLifecycleVersion() + "|" + assignment.getLastAppliedCommand() + "|"
                + assignment.getLastAppliedIdempotencyKey() + "|" + assignment.getEmployeeId() + "|"
                + (assignment.getEmployee() == null ? null : assignment.getEmployee().getDepartment())) + "|" + history;
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(source.getBytes(StandardCharsets.UTF_8)));
        } catch (java.security.NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    private String keyFingerprint(String key) {
        if (key == null) return null;
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(key.getBytes(StandardCharsets.UTF_8)));
        } catch (java.security.NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    public record JavaState(String status, long lifecycleVersion) {}
    public record DotNetState(Long assignmentId, String status, long lifecycleVersion, String lastCommand,
            String idempotencyKey, Integer employeeId, String department) {}
    public record EventView(UUID eventId, long lifecycleVersion, String eventType, String status, int attempts,
            String idempotencyKeyFingerprint, String requestedDepartment, boolean hasFailure) {}
    public record ReconciliationPreview(Long complaintId, JavaState javaState, DotNetState assignmentState,
            List<EventView> eventHistory, String diagnosis, String proposal, String requestedDepartment,
            String reason, String stateFingerprint, boolean repairAllowed) {}

    public record ProposalRequest(@NotBlank @Pattern(regexp = "[0-9a-fA-F]{64}") String previewFingerprint,
            @NotBlank @Size(max = 1000) String reason,
            @NotBlank @Pattern(regexp = "[0-9a-fA-F-]{36}") String idempotencyKey) {}
    public record OperationView(UUID operationId, Long complaintId, String state, String compensationType,
            String reason, Long requestingAdminId, Long approvingAdminId, Instant approvedAt,
            Long executingAdminId, Instant executionStartedAt, Long cancelledBy, Instant cancelledAt,
            long sourceLifecycleVersion, Long downstreamLifecycleVersion, String beforeStateFingerprint,
            String afterStateFingerprint, String idempotencyKeyFingerprint, int attemptCount,
            String lastFailureCategory, Instant createdAt, Instant updatedAt, Instant completedAt) {
        static OperationView from(ReconciliationOperation operation, String keyFingerprint) {
            return new OperationView(operation.getId(), operation.getComplaintId(), operation.getExecutionState(),
                    operation.getCompensationType(), operation.getReason(), operation.getRequestingAdminId(),
                    operation.getApprovingAdminId(), operation.getApprovedAt(), operation.getExecutingAdminId(),
                    operation.getExecutionStartedAt(), operation.getCancelledBy(), operation.getCancelledAt(),
                    operation.getSourceLifecycleVersion(),
                    operation.getDownstreamLifecycleVersion(), operation.getBeforeStateFingerprint(),
                    operation.getAfterStateFingerprint(), keyFingerprint, operation.getAttemptCount(),
                    operation.getLastFailureCategory(), operation.getCreatedAt(), operation.getUpdatedAt(),
                    operation.getCompletedAt());
        }
    }

    public record DeadEventDTO(UUID id, Long complaintId, String eventType, long aggregateVersion,
            int attempts, Instant createdAt, String failureReason) {
        static DeadEventDTO from(OutboxEvent event) {
            return new DeadEventDTO(event.getId(), event.getComplaintId(), event.getEventType(), event.getAggregateVersion(), event.getAttempts(), event.getCreatedAt(), event.getFailureReason());
        }
    }
}
