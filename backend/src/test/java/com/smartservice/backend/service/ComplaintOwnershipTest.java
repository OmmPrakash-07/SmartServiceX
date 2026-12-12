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
        AssignmentClient assignments = mock(AssignmentClient.class);
        User owner = new User("Owner", "owner@example.test", "hash", Role.USER);
        owner.setId(1L);
        Complaint complaint = new Complaint("title", "description", "Account", Priority.LOW, owner);
        complaint.setId(4L);
        complaint.setStatus(ComplaintStatus.RESOLVED);
        AssignmentResponseDTO assignment = new AssignmentResponseDTO();
        assignment.setId(8L);
        assignment.setComplaintId(4L);
        assignment.setEmployeeId(3);

        when(complaints.findById(4L)).thenReturn(Optional.of(complaint));
        when(complaints.save(complaint)).thenReturn(complaint);
        when(users.findByEmail("owner@example.test")).thenReturn(Optional.of(owner));
        when(assignments.getAssignmentByComplaintId(4L)).thenReturn(assignment);
        ComplaintService service = new ComplaintService(complaints, users, assignments, mock(DepartmentMappingService.class), mock(ClassificationClient.class));

        service.assertComplaintStatusAccess(4L, "owner@example.test", ComplaintStatus.CLOSED);
        service.updateStatus(4L, ComplaintStatus.CLOSED, "owner@example.test");

        verify(assignments).updateAssignmentStatus(8L, "CLOSED", 3);
        assertEquals(ComplaintStatus.CLOSED, complaint.getStatus());
    }
}
