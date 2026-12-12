package com.smartservice.backend.service;

import com.smartservice.backend.entity.*;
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
}
