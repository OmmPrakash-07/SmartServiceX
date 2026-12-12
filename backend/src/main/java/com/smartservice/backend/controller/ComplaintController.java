package com.smartservice.backend.controller;

import com.smartservice.backend.dto.AssignmentResponseDTO;
import com.smartservice.backend.dto.ComplaintCreateRequestDTO;
import com.smartservice.backend.dto.ComplaintResponseDTO;
import com.smartservice.backend.dto.ComplaintStatusUpdateRequestDTO;
import com.smartservice.backend.service.ComplaintService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import org.springframework.security.core.Authentication;
import com.smartservice.backend.security.UserPrincipal;

@RestController
@RequestMapping("/api/complaints")
public class ComplaintController {

        private final ComplaintService complaintService;

        public ComplaintController(ComplaintService complaintService) {
                this.complaintService = complaintService;
        }

        @PostMapping
        @PreAuthorize("hasAnyRole('USER', 'EMPLOYEE', 'ADMIN')")
        public ResponseEntity<ComplaintResponseDTO> createComplaint(
                        Authentication authentication,
                        @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
                        @Valid @RequestBody ComplaintCreateRequestDTO request) {

                if (idempotencyKey != null && (idempotencyKey.isBlank() || idempotencyKey.length() > 100)) {
                        throw new IllegalArgumentException("Idempotency-Key must be 1 to 100 characters");
                }

                ComplaintResponseDTO createdComplaint =
                                complaintService.createComplaint(
                                                request,
                                                ((UserPrincipal) authentication.getPrincipal()).email(), idempotencyKey);

                return ResponseEntity
                                .status(HttpStatus.CREATED)
                                .body(createdComplaint);
        }

        @GetMapping
        @PreAuthorize("hasRole('ADMIN')")
        public ResponseEntity<List<ComplaintResponseDTO>> getAllComplaints() {

                return ResponseEntity.ok(
                                complaintService.getAllComplaints());
        }

        @GetMapping("/{id}")
        @PreAuthorize("hasAnyRole('USER', 'EMPLOYEE', 'ADMIN')")
        public ResponseEntity<ComplaintResponseDTO> getComplaintById(
                        Authentication authentication,
                        @PathVariable Long id) {

                complaintService.assertComplaintAccess(id, ((UserPrincipal) authentication.getPrincipal()).email());

                return ResponseEntity.ok(
                                complaintService.getComplaintById(id, ((UserPrincipal) authentication.getPrincipal()).email()));
        }

        /*
         * Get assignment details for a complaint.
         *
         * React calls the Java backend instead of
         * directly calling the C# Assignment Service.
         */
        @GetMapping("/{id}/assignment")
        @PreAuthorize("hasAnyRole('USER', 'EMPLOYEE', 'ADMIN')")
        public ResponseEntity<AssignmentResponseDTO> getAssignmentByComplaintId(
                        Authentication authentication,
                        @PathVariable Long id) {

                complaintService.assertComplaintAccess(id, ((UserPrincipal) authentication.getPrincipal()).email());

                return ResponseEntity.ok(
                                complaintService.getAssignmentByComplaintId(id, ((UserPrincipal) authentication.getPrincipal()).email()));
        }

        @GetMapping("/user/{userId}")
        @PreAuthorize("hasAnyRole('USER', 'EMPLOYEE', 'ADMIN')")
        public ResponseEntity<List<ComplaintResponseDTO>> getComplaintsByUser(
                        Authentication authentication,
                        @PathVariable Long userId) {

                return ResponseEntity.ok(
                        complaintService.getComplaintsByUser(userId, ((UserPrincipal) authentication.getPrincipal()).email()));
        }

        @PutMapping("/{id}/status")
        @PreAuthorize("hasAnyRole('USER', 'EMPLOYEE', 'ADMIN')")
        public ResponseEntity<ComplaintResponseDTO> updateStatus(
                        Authentication authentication,
                        @PathVariable Long id,
                        @Valid @RequestBody ComplaintStatusUpdateRequestDTO request) {

                if (request.getStatus() != com.smartservice.backend.entity.ComplaintStatus.REOPENED
                        && request.getStatus() != com.smartservice.backend.entity.ComplaintStatus.IN_PROGRESS
                        && request.getStatus() != com.smartservice.backend.entity.ComplaintStatus.RESOLVED
                        && request.getStatus() != com.smartservice.backend.entity.ComplaintStatus.CLOSED) {
                        throw new IllegalArgumentException("Status cannot be changed to this value directly");
                }
                complaintService.assertComplaintStatusAccess(id, ((UserPrincipal) authentication.getPrincipal()).email(), request.getStatus());
                if (request.getStatus() == com.smartservice.backend.entity.ComplaintStatus.REOPENED) {
                        complaintService.assertComplaintAccess(id, ((UserPrincipal) authentication.getPrincipal()).email());
                }

                return ResponseEntity.ok(
                        complaintService.updateStatus(
                                                id,
                                                request.getStatus(),
                                                ((UserPrincipal) authentication.getPrincipal()).email()));
        }

        @DeleteMapping("/{id}")
        @PreAuthorize("hasRole('ADMIN')")
        public ResponseEntity<Void> deleteComplaint(
                        @PathVariable Long id) {

                complaintService.deleteComplaint(id);

                return ResponseEntity.noContent().build();
        }
}
