package com.smartservice.backend.controller;

import com.smartservice.backend.dto.AssignmentResponseDTO;
import com.smartservice.backend.entity.ComplaintStatus;
import com.smartservice.backend.service.AssignmentClient;
import com.smartservice.backend.service.ComplaintService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import org.springframework.security.core.Authentication;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import com.smartservice.backend.security.UserPrincipal;

@RestController
@RequestMapping("/api/assignments")
public class AssignmentController {

    public record ManualAssignmentRequest(@NotNull Long complaintId, @NotNull Integer employeeId) {}
    public record StatusUpdateRequest(@jakarta.validation.constraints.NotBlank String status) {}

    private final AssignmentClient assignmentClient;
    private final ComplaintService complaintService;
    private final com.smartservice.backend.service.ReportingClient reportingClient;

    public AssignmentController(
            AssignmentClient assignmentClient,
            ComplaintService complaintService,
            com.smartservice.backend.service.ReportingClient reportingClient
    ) {
        this.assignmentClient = assignmentClient;
        this.complaintService = complaintService;
        this.reportingClient = reportingClient;
    }

    @GetMapping("/reports")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<java.util.Map<?, ?>> getReport() {
        return ResponseEntity.ok(reportingClient.getReport());
    }

    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<List<AssignmentResponseDTO>> getAllAssignments() {

        return ResponseEntity.ok(
                assignmentClient.getAllAssignments()
        );
    }

    @GetMapping("/employees")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<List<AssignmentResponseDTO.EmployeeResponseDTO>> getAllEmployees() {

        return ResponseEntity.ok(
                assignmentClient.getAllEmployees()
        );
    }

    @PutMapping("/{id}/status")
    @PreAuthorize("hasAnyRole('EMPLOYEE', 'ADMIN')")
    public ResponseEntity<AssignmentResponseDTO> updateAssignmentStatus(
            Authentication authentication,
            @PathVariable Long id,
            @Valid @RequestBody StatusUpdateRequest request
    ) {

        if ("CLOSED".equalsIgnoreCase(request.status())
                && authentication.getAuthorities().stream().noneMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()))) {
            throw new org.springframework.security.access.AccessDeniedException("Only administrators may close assignments");
        }

        String status = request.status();
        if (!List.of("IN_PROGRESS", "COMPLETED", "CLOSED").contains(status.toUpperCase(java.util.Locale.ROOT))) {
            throw new IllegalArgumentException("Invalid assignment status");
        }

        AssignmentResponseDTO assignment = assignmentClient.getAssignmentByComplaintIdFromId(id);
        if (assignment == null || assignment.getEmployeeId() == null) throw new IllegalArgumentException("Assignment not found");
        boolean admin = authentication.getAuthorities().stream().anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
        Integer employeeId = admin ? assignment.getEmployeeId() : ((UserPrincipal) authentication.getPrincipal()).employeeId();
        if (employeeId == null) throw new org.springframework.security.access.AccessDeniedException("Employee account is not linked");
        if (!admin && !assignment.getEmployeeId().equals(employeeId)) {
            throw new org.springframework.security.access.AccessDeniedException("Assignment is not owned by this employee");
        }
        AssignmentResponseDTO updatedAssignment =
                assignmentClient.updateAssignmentStatus(
                        id,
                        status,
                        employeeId
                );

        if ("IN_PROGRESS".equalsIgnoreCase(status)) {

            complaintService.updateStatus(updatedAssignment.getComplaintId(), ComplaintStatus.IN_PROGRESS);

        } else if ("COMPLETED".equalsIgnoreCase(status)) {

            complaintService.updateStatus(updatedAssignment.getComplaintId(), ComplaintStatus.RESOLVED);
        }

        return ResponseEntity.ok(updatedAssignment);
    }

    @GetMapping("/mine")
    @PreAuthorize("hasRole('EMPLOYEE')")
    public ResponseEntity<List<AssignmentResponseDTO>> getMyAssignments(Authentication authentication) {
        Integer employeeId = ((UserPrincipal) authentication.getPrincipal()).employeeId();
        if (employeeId == null) throw new org.springframework.security.access.AccessDeniedException("Employee account is not linked");
        return ResponseEntity.ok(assignmentClient.getAssignmentsByEmployee(employeeId));
    }

    @GetMapping("/employee-profile")
    @PreAuthorize("hasRole('EMPLOYEE')")
    public ResponseEntity<AssignmentResponseDTO.EmployeeResponseDTO> getMyEmployeeProfile(Authentication authentication) {
        Integer employeeId = ((UserPrincipal) authentication.getPrincipal()).employeeId();
        if (employeeId == null) throw new org.springframework.security.access.AccessDeniedException("Employee account is not linked");
        return ResponseEntity.ok(assignmentClient.getEmployee(employeeId));
    }

    public record AvailabilityRequest(@jakarta.validation.constraints.NotNull Boolean isAvailable) {}

    @PutMapping("/employee-availability")
    @PreAuthorize("hasRole('EMPLOYEE')")
    public ResponseEntity<AssignmentResponseDTO.EmployeeResponseDTO> updateMyAvailability(Authentication authentication, @Valid @RequestBody AvailabilityRequest request) {
        Integer employeeId = ((UserPrincipal) authentication.getPrincipal()).employeeId();
        if (employeeId == null) throw new org.springframework.security.access.AccessDeniedException("Employee account is not linked");
        return ResponseEntity.ok(assignmentClient.updateAvailability(employeeId, request.isAvailable()));
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<AssignmentResponseDTO> assignManually(@Valid @RequestBody ManualAssignmentRequest request) {
        complaintService.assertManualAssignmentAllowed(request.complaintId());
        AssignmentResponseDTO assignment = assignmentClient.assignManually(request.complaintId(), request.employeeId());
        if (assignment == null || !request.complaintId().equals(assignment.getComplaintId())) throw new IllegalStateException("Assignment service returned an invalid assignment response");
        complaintService.updateStatus(request.complaintId(), ComplaintStatus.ASSIGNED);
        return ResponseEntity.status(201).body(assignment);
    }
}
