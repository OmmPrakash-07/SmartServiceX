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
                        @Valid @RequestBody ComplaintCreateRequestDTO request) {

                ComplaintResponseDTO createdComplaint =
                                complaintService.createComplaint(
                                                request,
                                                authentication.getName());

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

                return ResponseEntity.ok(
                                complaintService.getComplaintById(id, authentication.getName()));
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

                return ResponseEntity.ok(
                                complaintService.getAssignmentByComplaintId(id, authentication.getName()));
        }

        @GetMapping("/user/{userId}")
        @PreAuthorize("hasAnyRole('USER', 'EMPLOYEE', 'ADMIN')")
        public ResponseEntity<List<ComplaintResponseDTO>> getComplaintsByUser(
                        Authentication authentication,
                        @PathVariable Long userId) {

                return ResponseEntity.ok(
                                complaintService.getComplaintsByUser(userId, authentication.getName()));
        }

        @PutMapping("/{id}/status")
        @PreAuthorize("hasAnyRole('USER', 'EMPLOYEE', 'ADMIN')")
        public ResponseEntity<ComplaintResponseDTO> updateStatus(
                        Authentication authentication,
                        @PathVariable Long id,
                        @Valid @RequestBody ComplaintStatusUpdateRequestDTO request) {

                return ResponseEntity.ok(
                                complaintService.updateStatus(
                                                id,
                                                request.getStatus(),
                                                authentication.getName()));
        }

        @DeleteMapping("/{id}")
        @PreAuthorize("hasRole('ADMIN')")
        public ResponseEntity<Void> deleteComplaint(
                        @PathVariable Long id) {

                complaintService.deleteComplaint(id);

                return ResponseEntity.noContent().build();
        }
}
