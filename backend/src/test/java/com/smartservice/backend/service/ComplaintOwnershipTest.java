package com.smartservice.backend.service;

import com.smartservice.backend.entity.*;
import com.smartservice.backend.dto.AssignmentResponseDTO;
import com.smartservice.backend.repository.ComplaintRepository;
import com.smartservice.backend.repository.UserRepository;
import org.junit.jupiter.api.Test;
import java.util.Optional;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ComplaintOwnershipTest {
    @Test
    void rejectsComplaintReadForDifferentUser() {
        ComplaintRepository complaints = mock(ComplaintRepository.class);
        UserRepository users = mock(UserRepository.class);
        User owner = new User("Owner", "owner@example.test", "hash", Role.USER);
        owner.setId(1L);
        User other = new User("Other", "other@example.test", "hash", Role.USER);
        other.setId(2L);
        Complaint complaint = new Complaint("title", "description", "Account", Priority.LOW, owner);
        complaint.setId(4L);
        when(complaints.findById(4L)).thenReturn(Optional.of(complaint));
        when(users.findByEmail("other@example.test")).thenReturn(Optional.of(other));
        ComplaintService service = new ComplaintService(complaints, users, mock(AssignmentClient.class), mock(DepartmentMappingService.class), mock(ClassificationClient.class));

        assertThrows(org.springframework.security.access.AccessDeniedException.class,
                () -> service.getComplaintById(4L, "other@example.test"));
    }

    @Test
    void complaintOwnerCanCloseResolvedComplaintAndAssignmentIsSynchronized() {
        ComplaintRepository complaints = mock(ComplaintRepository.class);
        UserRepository users = mock(UserRepository.class);
        ComplaintOutboxService outbox = mock(ComplaintOutboxService.class);
        OutboxWorker worker = mock(OutboxWorker.class);
        AssignmentClient assignments = mock(AssignmentClient.class);
        User owner = new User("Owner", "owner@example.test", "hash", Role.USER);
        owner.setId(1L);
        Complaint complaint = new Complaint("title", "description", "Account", Priority.LOW, owner);
        complaint.setId(4L);
        complaint.setStatus(ComplaintStatus.RESOLVED);
        complaint.setAggregateVersion(1L);
        AssignmentResponseDTO assignment = new AssignmentResponseDTO();
        assignment.setId(8L);
        assignment.setComplaintId(4L);
        assignment.setEmployeeId(3);

        when(complaints.findById(4L)).thenReturn(Optional.of(complaint));
        when(outbox.getComplaint(4L)).thenReturn(complaint);
        when(outbox.transition(eq(4L), eq(ComplaintStatus.RESOLVED), eq(ComplaintStatus.CLOSED),
                eq(OutboxEvent.LIFECYCLE), anyMap())).thenReturn(java.util.UUID.randomUUID());
        when(outbox.getComplaint(4L)).thenReturn(complaint);
        when(users.findByEmail("owner@example.test")).thenReturn(Optional.of(owner));
        when(assignments.getAssignmentByComplaintId(4L)).thenReturn(assignment);
        DepartmentMappingService departments = mock(DepartmentMappingService.class);
        when(departments.getDepartment("Account")).thenReturn("Finance");
        ComplaintService service = new ComplaintService(complaints, users, assignments, departments,
                mock(ClassificationClient.class), outbox, worker);

        service.assertComplaintStatusAccess(4L, "owner@example.test", ComplaintStatus.CLOSED);
        service.updateStatus(4L, ComplaintStatus.CLOSED, "owner@example.test");

        verify(outbox).transition(eq(4L), eq(ComplaintStatus.RESOLVED), eq(ComplaintStatus.CLOSED),
                eq(OutboxEvent.LIFECYCLE), anyMap());
        verify(worker).process(any(java.util.UUID.class));
        assertEquals(ComplaintStatus.RESOLVED, complaint.getStatus(),
                "the durable outbox transition is responsible for changing persisted complaint state");
    }

    @Test
    void assignedEmployeeCanResolveInProgressComplaintThroughLifecycleOutbox() {
        ComplaintRepository complaints = mock(ComplaintRepository.class);
        UserRepository users = mock(UserRepository.class);
        ComplaintOutboxService outbox = mock(ComplaintOutboxService.class);
        OutboxWorker worker = mock(OutboxWorker.class);
        AssignmentClient assignments = mock(AssignmentClient.class);
        User owner = new User("Owner", "owner@example.test", "hash", Role.USER);
        owner.setId(1L);
        Complaint complaint = new Complaint("title", "description", "Account", Priority.LOW, owner);
        complaint.setId(4L);
        complaint.setStatus(ComplaintStatus.IN_PROGRESS);
        complaint.setAggregateVersion(2L);
        User employee = new User("Employee", "employee@example.test", "hash", Role.EMPLOYEE);
        employee.setId(3L);
        employee.setEmployeeId(9);
        AssignmentResponseDTO assignment = new AssignmentResponseDTO();
        assignment.setId(8L);
        assignment.setComplaintId(4L);
        assignment.setEmployeeId(9);
        when(complaints.findById(4L)).thenReturn(Optional.of(complaint));
        when(outbox.getComplaint(4L)).thenReturn(complaint);
        when(users.findByEmail("employee@example.test")).thenReturn(Optional.of(employee));
        when(assignments.getAssignmentByComplaintId(4L)).thenReturn(assignment);
        when(outbox.transition(eq(4L), eq(ComplaintStatus.IN_PROGRESS), eq(ComplaintStatus.RESOLVED),
                eq(OutboxEvent.LIFECYCLE), anyMap())).thenReturn(java.util.UUID.randomUUID());
        DepartmentMappingService departments = mock(DepartmentMappingService.class);
        when(departments.getDepartment("Account")).thenReturn("Finance");
        ComplaintService service = new ComplaintService(complaints, users, assignments, departments,
                mock(ClassificationClient.class), outbox, worker);

        service.assertComplaintStatusAccess(4L, "employee@example.test", ComplaintStatus.RESOLVED);
        service.updateStatus(4L, ComplaintStatus.RESOLVED, "employee@example.test");

        verify(outbox).transition(eq(4L), eq(ComplaintStatus.IN_PROGRESS), eq(ComplaintStatus.RESOLVED),
                eq(OutboxEvent.LIFECYCLE), anyMap());
        verify(worker).process(any(java.util.UUID.class));
    }
}
