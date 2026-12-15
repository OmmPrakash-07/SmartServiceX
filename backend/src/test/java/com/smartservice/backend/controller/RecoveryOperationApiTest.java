package com.smartservice.backend.controller;

import com.smartservice.backend.dto.AssignmentResponseDTO;
import com.smartservice.backend.entity.*;
import com.smartservice.backend.repository.ComplaintRepository;
import com.smartservice.backend.repository.OutboxEventRepository;
import com.smartservice.backend.repository.ReconciliationOperationRepository;
import com.smartservice.backend.repository.UserRepository;
import com.smartservice.backend.security.UserPrincipal;
import com.smartservice.backend.service.AssignmentClient;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class RecoveryOperationApiTest {
    @Autowired MockMvc mvc;
    @Autowired UserRepository users;
    @Autowired ComplaintRepository complaints;
    @Autowired OutboxEventRepository events;
    @Autowired ReconciliationOperationRepository operations;
    @org.springframework.test.context.bean.override.mockito.MockitoBean
    AssignmentClient assignmentClient;

    @Test
    @Transactional
    void adminsCanRecordBlockedDispositionWithoutChangingComplaintAssignmentOrDeadEvent() throws Exception {
        User requester = users.saveAndFlush(admin("requester@example.test"));
        User approver = users.saveAndFlush(admin("approver@example.test"));
        Complaint complaint = complaints.saveAndFlush(new Complaint("Historical discrepancy", "Synthetic test data",
                "SUPPORT", Priority.MEDIUM, requester));
        complaint.setStatus(ComplaintStatus.ASSIGNED);
        complaint.setAggregateVersion(1L);
        complaints.saveAndFlush(complaint);
        OutboxEvent deadEvent = events.saveAndFlush(new OutboxEvent(complaint.getId(), OutboxEvent.DESIRED_ASSIGNMENT,
                1L, Map.of("department", "Customer Support", "status", "ASSIGNED"), "old-key"));
        deadEvent.setStatus(OutboxEvent.DEAD);
        deadEvent.setAttempts(12);
        deadEvent.setFailureReason("Assignment service HTTP 409");
        events.saveAndFlush(deadEvent);


        when(assignmentClient.getAssignmentByComplaintId(complaint.getId())).thenReturn(financeAssignment(complaint.getId()));

        var previewResult = mvc.perform(get("/api/admin/recovery/events/complaints/{id}/preview", complaint.getId())
                        .with(asAdmin(requester)))
                .andExpect(status().isOk()).andReturn();
        String previewJson = previewResult.getResponse().getContentAsString();
        String fingerprint = previewJson.replaceAll("(?s).*\\\"stateFingerprint\\\":\\\"([^\\\"]+)\\\".*", "$1");
        String requestJson = "{\"previewFingerprint\":\"" + fingerprint
                + "\",\"reason\":\"Insufficient event and employee evidence; retain for manual review\","
                + "\"idempotencyKey\":\"123e4567-e89b-42d3-a456-426614174000\"}";
        var proposalResult = mvc.perform(post("/api/admin/recovery/events/complaints/{id}/proposals", complaint.getId())
                        .with(asAdmin(requester)).contentType(MediaType.APPLICATION_JSON).content(requestJson))
                .andExpect(status().isCreated()).andReturn();
        String operationIdJson = proposalResult.getResponse().getContentAsString();
        UUID operationId = UUID.fromString(operationIdJson.replaceAll("(?s).*\\\"operationId\\\":\\\"([^\\\"]+)\\\".*", "$1"));

        mvc.perform(post("/api/admin/recovery/events/operations/{id}/approve", operationId)
                        .with(asAdmin(requester)))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/admin/recovery/events/operations/{id}/approve", operationId)
                        .with(asAdmin(approver)))
                .andExpect(status().isOk());
        mvc.perform(post("/api/admin/recovery/events/operations/{id}/execute", operationId)
                        .with(asAdmin(approver)))
                .andExpect(status().isOk());

        var operation = operations.findById(operationId).orElseThrow();
        assertEquals(ReconciliationOperation.BLOCKED_MANUAL, operation.getExecutionState());
        assertEquals(requester.getId(), operation.getRequestingAdminId());
        assertEquals(approver.getId(), operation.getApprovingAdminId());
        assertEquals(approver.getId(), operation.getExecutingAdminId());
        assertEquals(fingerprint, operation.getBeforeStateFingerprint());
        assertEquals(fingerprint, operation.getAfterStateFingerprint());
        assertEquals(ComplaintStatus.ASSIGNED, complaints.findById(complaint.getId()).orElseThrow().getStatus());
        assertEquals(1L, complaints.findById(complaint.getId()).orElseThrow().getAggregateVersion());
        assertEquals(OutboxEvent.DEAD, events.findById(deadEvent.getId()).orElseThrow().getStatus());
        assertEquals(1, operations.findByComplaintIdOrderByCreatedAtDesc(complaint.getId()).size());
    }

    private User admin(String email) {
        var user = new User("Test Admin", email, "unused-test-password", Role.ADMIN);
        user.setTokenVersion(0L);
        return user;
    }

    private RequestPostProcessor asAdmin(User user) {
        var principal = new UserPrincipal(user.getId(), user.getEmail(), Role.ADMIN.name(), null);
        var token = new UsernamePasswordAuthenticationToken(principal, null,
                List.of(new SimpleGrantedAuthority("ROLE_ADMIN")));
        return authentication(token);
    }

    private AssignmentResponseDTO financeAssignment(Long complaintId) {
        var employee = new AssignmentResponseDTO.EmployeeResponseDTO();
        employee.setDepartment("Finance");
        var assignment = new AssignmentResponseDTO();
        assignment.setId(77L);
        assignment.setComplaintId(complaintId);
        assignment.setEmployeeId(9);
        assignment.setStatus("IN_PROGRESS");
        assignment.setLastAppliedLifecycleVersion(5L);
        assignment.setLastAppliedIdempotencyKey("downstream-v5");
        assignment.setLastAppliedCommand("REOPENED");
        assignment.setEmployee(employee);
        return assignment;
    }
}
