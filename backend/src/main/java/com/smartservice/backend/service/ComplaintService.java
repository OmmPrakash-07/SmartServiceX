package com.smartservice.backend.service;

import com.smartservice.backend.dto.AssignmentResponseDTO;
import com.smartservice.backend.dto.ComplaintClassificationResponseDTO;
import com.smartservice.backend.dto.ComplaintCreateRequestDTO;
import com.smartservice.backend.dto.ComplaintResponseDTO;
import com.smartservice.backend.dto.UserResponseDTO;
import com.smartservice.backend.entity.Complaint;
import com.smartservice.backend.entity.ComplaintStatus;
import com.smartservice.backend.entity.Priority;
import com.smartservice.backend.entity.User;
import com.smartservice.backend.repository.ComplaintRepository;
import com.smartservice.backend.repository.UserRepository;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Propagation;

import java.util.List;

@Service
public class ComplaintService {

    private final ComplaintRepository complaintRepository;
    private final UserRepository userRepository;
    private final AssignmentClient assignmentClient;
    private final DepartmentMappingService departmentMappingService;
    private final ClassificationClient classificationClient;

    public ComplaintService(
            ComplaintRepository complaintRepository,
            UserRepository userRepository,
            AssignmentClient assignmentClient,
            DepartmentMappingService departmentMappingService,
            ClassificationClient classificationClient
    ) {
        this.complaintRepository = complaintRepository;
        this.userRepository = userRepository;
        this.assignmentClient = assignmentClient;
        this.departmentMappingService = departmentMappingService;
        this.classificationClient = classificationClient;
    }

    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public ComplaintResponseDTO createComplaint(
            ComplaintCreateRequestDTO request,
            String email
    ) {

        User user = userRepository.findByEmail(email.trim().toLowerCase(java.util.Locale.ROOT))
                .orElseThrow(() ->
                        new RuntimeException("User not found"));

        /*
         * Classify the complaint using the Python
         * classification service.
         */
        ComplaintClassificationResponseDTO classification =
                classificationClient.classify(
                        request.getTitle(),
                        request.getDescription()
                );

        /*
         * Create the complaint using the category
         * and priority returned by the classifier.
         */
        Complaint complaint = new Complaint(
                request.getTitle(),
                request.getDescription(),
                classification.getCategory(),
                Priority.valueOf(
                        classification.getPriority().toUpperCase()
                ),
                user
        );

        complaint.setStatus(ComplaintStatus.OPEN);

        Complaint savedComplaint =
                complaintRepository.save(complaint);

        /*
         * Determine the department from the classified
         * complaint category.
         */
        String department =
                departmentMappingService.getDepartment(
                        classification.getCategory()
                );

        /*
         * Automatically assign the complaint
         * through the C# Assignment Service.
         */
        assignmentClient.autoAssign(
                savedComplaint.getId(),
                department
        );

        savedComplaint.setStatus(ComplaintStatus.ASSIGNED);
        savedComplaint = complaintRepository.save(savedComplaint);

        return mapToDTO(savedComplaint);
    }

    @Transactional(readOnly = true)
    public List<ComplaintResponseDTO> getAllComplaints() {

        return complaintRepository.findAll()
                .stream()
                .map(this::mapToDTO)
                .toList();
    }

    @Transactional(readOnly = true)
    public ComplaintResponseDTO getComplaintById(Long id, String email) {

        Complaint complaint = getComplaintEntityById(id);
        User requester = userRepository.findByEmail(email).orElseThrow();
        if (requester.getRole() != com.smartservice.backend.entity.Role.ADMIN
                && requester.getRole() != com.smartservice.backend.entity.Role.EMPLOYEE
                && !complaint.getUser().getId().equals(requester.getId())) {
            throw new AccessDeniedException("Access denied");
        }

        return mapToDTO(complaint);
    }

    @Transactional(readOnly = true)
    public List<ComplaintResponseDTO> getComplaintsByUser(
            Long userId, String email
    ) {

        User requester = userRepository.findByEmail(email).orElseThrow();
        if (!requester.getId().equals(userId) && requester.getRole() != com.smartservice.backend.entity.Role.ADMIN) {
            throw new AccessDeniedException("Access denied");
        }

        if (!userRepository.existsById(userId)) {
            throw new RuntimeException("User not found");
        }

        return complaintRepository.findByUserId(userId)
                .stream()
                .map(this::mapToDTO)
                .toList();
    }

    /*
     * Get assignment details from the C# Assignment Service.
     */
    public AssignmentResponseDTO getAssignmentByComplaintId(
            Long complaintId, String email
    ) {

        requireOwnerOrAdmin(getComplaintEntityById(complaintId), email);

        return assignmentClient.getAssignmentByComplaintId(
                complaintId
        );
    }

    /*
     * Get all assignments from the C# Assignment Service.
     */
    public List<AssignmentResponseDTO> getAllAssignments() {

        return assignmentClient.getAllAssignments();
    }

    public ComplaintResponseDTO updateStatus(
            Long id,
            ComplaintStatus status,
            String email
    ) {

        Complaint complaint = getComplaintEntityById(id);
        User requester = userRepository.findByEmail(email).orElseThrow();
        if (status == ComplaintStatus.REOPENED) {
        if (requester.getRole() != com.smartservice.backend.entity.Role.ADMIN
                && requester.getRole() != com.smartservice.backend.entity.Role.EMPLOYEE
                    && !complaint.getUser().getId().equals(requester.getId())) {
                throw new AccessDeniedException("Access denied");
            }
            if (complaint.getStatus() != ComplaintStatus.RESOLVED && complaint.getStatus() != ComplaintStatus.CLOSED) {
                throw new IllegalArgumentException("Only resolved complaints can be reopened");
            }
            assignmentClient.reopenAssignment(id);
        } else if (requester.getRole() != com.smartservice.backend.entity.Role.ADMIN
                && requester.getRole() != com.smartservice.backend.entity.Role.EMPLOYEE) {
            throw new AccessDeniedException("Access denied");
        }
        boolean valid = status == ComplaintStatus.REOPENED
                || (switch (status) {
            case CLOSED -> complaint.getStatus() == ComplaintStatus.RESOLVED;
            case REOPENED -> complaint.getStatus() == ComplaintStatus.RESOLVED || complaint.getStatus() == ComplaintStatus.CLOSED;
            case IN_PROGRESS -> complaint.getStatus() == ComplaintStatus.ASSIGNED || complaint.getStatus() == ComplaintStatus.REOPENED;
            case ASSIGNED -> complaint.getStatus() == ComplaintStatus.OPEN || complaint.getStatus() == ComplaintStatus.REOPENED;
            default -> false;
        });
        if (!valid) {
            throw new IllegalArgumentException("Invalid complaint status transition");
        }
        complaint.setStatus(status);

        Complaint updatedComplaint =
                complaintRepository.save(complaint);

        return mapToDTO(updatedComplaint);
    }

    public ComplaintResponseDTO updateStatus(Long id, ComplaintStatus status) {
        Complaint complaint = getComplaintEntityById(id);
        boolean valid = switch (status) {
            case IN_PROGRESS -> complaint.getStatus() == ComplaintStatus.ASSIGNED;
            case RESOLVED -> complaint.getStatus() == ComplaintStatus.IN_PROGRESS;
            default -> false;
        };
        if (!valid) throw new IllegalArgumentException("Invalid complaint status transition");
        complaint.setStatus(status);
        return mapToDTO(complaintRepository.save(complaint));
    }

    private void requireOwnerOrAdmin(Complaint complaint, String email) {
        User requester = userRepository.findByEmail(email).orElseThrow();
        if (requester.getRole() != com.smartservice.backend.entity.Role.ADMIN
                && requester.getRole() != com.smartservice.backend.entity.Role.EMPLOYEE
                && !complaint.getUser().getId().equals(requester.getId())) {
            throw new AccessDeniedException("Access denied");
        }
    }

    public void deleteComplaint(Long id) {

        if (!complaintRepository.existsById(id)) {
            throw new RuntimeException("Complaint not found");
        }

        complaintRepository.deleteById(id);
    }

    private Complaint getComplaintEntityById(Long id) {

        return complaintRepository.findById(id)
                .orElseThrow(() ->
                        new RuntimeException("Complaint not found"));
    }

    private ComplaintResponseDTO mapToDTO(
            Complaint complaint
    ) {

        User user = complaint.getUser();

        UserResponseDTO userDTO =
                new UserResponseDTO(
                        user.getId(),
                        user.getName(),
                        user.getEmail(),
                        user.getRole(),
                        user.getCreatedAt()
                );

        return new ComplaintResponseDTO(
                complaint.getId(),
                complaint.getTitle(),
                complaint.getDescription(),
                complaint.getCategory(),
                complaint.getPriority(),
                complaint.getStatus(),
                complaint.getCreatedAt(),
                complaint.getUpdatedAt(),
                userDTO
        );
    }
}
