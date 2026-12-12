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

    public Integer getEmployeeId(String email) {
        User user = userRepository.findByEmail(email).orElseThrow();
        if (user.getEmployeeId() == null) {
            throw new AccessDeniedException("Employee account is not linked to an employee record");
        }
        return user.getEmployeeId();
    }

    public void assertManualAssignmentAllowed(Long id) {
        Complaint complaint = getComplaintEntityById(id);
        if (complaint.getStatus() != ComplaintStatus.OPEN && complaint.getStatus() != ComplaintStatus.REOPENED) {
            throw new IllegalArgumentException("Only open or reopened complaints can be assigned");
        }
    }

    public void assertComplaintAccess(Long id, String email) {
        Complaint complaint = getComplaintEntityById(id);
        User requester = userRepository.findByEmail(email).orElseThrow();
        if (requester.getRole() == com.smartservice.backend.entity.Role.ADMIN) return;
        if (requester.getRole() == com.smartservice.backend.entity.Role.EMPLOYEE && requester.getEmployeeId() != null) {
            AssignmentResponseDTO assignment = assignmentClient.getAssignmentByComplaintId(id);
            if (assignment != null && requester.getEmployeeId().equals(assignment.getEmployeeId())) return;
        }
        if (!complaint.getUser().getId().equals(requester.getId())) throw new AccessDeniedException("Access denied");
    }

    public void assertComplaintStatusAccess(Long id, String email, ComplaintStatus status) {
        User requester = userRepository.findByEmail(email).orElseThrow();
        if (requester.getRole() == com.smartservice.backend.entity.Role.ADMIN) return;
        if (status == ComplaintStatus.REOPENED || status == ComplaintStatus.CLOSED) {
            if (complaintRepository.findById(id).filter(c -> c.getUser().getId().equals(requester.getId())).isPresent()) return;
            throw new AccessDeniedException("Access denied");
        }
        if (requester.getRole() == com.smartservice.backend.entity.Role.EMPLOYEE) {
            assertComplaintAccess(id, email);
            return;
        }
        throw new AccessDeniedException("Access denied");
    }

    @Transactional
    public void linkEmployee(String email, Integer employeeId) {
        User user = userRepository.findByEmail(email).orElseThrow();
        if (user.getRole() != com.smartservice.backend.entity.Role.EMPLOYEE) {
            throw new IllegalArgumentException("Only employee accounts can be linked");
        }
        if (!assignmentClient.getAllEmployees().stream().anyMatch(e -> employeeId.equals(e.getId()))) {
            throw new IllegalArgumentException("Employee record not found");
        }
        var employee = assignmentClient.getAllEmployees().stream().filter(e -> employeeId.equals(e.getId())).findFirst().orElseThrow();
        if (!user.getEmail().equalsIgnoreCase(employee.getEmail())) {
            throw new AccessDeniedException("Employee account email must match the employee record");
        }
        user.setEmployeeId(employeeId);
    }

    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public ComplaintResponseDTO createComplaint(
            ComplaintCreateRequestDTO request,
            String email,
            String idempotencyKey
    ) {

        User user = userRepository.findByEmail(email.trim().toLowerCase(java.util.Locale.ROOT))
                .orElseThrow(() ->
                        new RuntimeException("User not found"));

        if (idempotencyKey != null && !idempotencyKey.isBlank()) {
            var existing = complaintRepository.findByIdempotencyKey(idempotencyKey);
            if (existing.isPresent()) {
                if (!existing.get().getUser().getId().equals(user.getId())) throw new AccessDeniedException("Idempotency key already belongs to another account");
                Complaint existingComplaint = existing.get();
                if (existingComplaint.getStatus() == ComplaintStatus.OPEN) {
                    String department = departmentMappingService.getDepartment(existingComplaint.getCategory());
                    AssignmentResponseDTO assignment = assignmentClient.autoAssign(existingComplaint.getId(), department);
                    if (assignment == null || assignment.getComplaintId() == null || !assignment.getComplaintId().equals(existingComplaint.getId())) {
                        throw new IllegalStateException("Assignment service returned an invalid assignment response");
                    }
                    existingComplaint.setStatus(ComplaintStatus.ASSIGNED);
                    existingComplaint = complaintRepository.save(existingComplaint);
                }
                return mapToDTO(existingComplaint);
            }
        }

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

        complaint.setIdempotencyKey(idempotencyKey);
        Complaint savedComplaint = complaintRepository.save(complaint);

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
        AssignmentResponseDTO assignment = assignmentClient.autoAssign(savedComplaint.getId(), department);
        if (assignment == null || assignment.getComplaintId() == null || !assignment.getComplaintId().equals(savedComplaint.getId())) {
            throw new IllegalStateException("Assignment service returned an invalid assignment response");
        }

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
        boolean admin = requester.getRole() == com.smartservice.backend.entity.Role.ADMIN;
        boolean owner = complaint.getUser().getId().equals(requester.getId());
        if (status == ComplaintStatus.REOPENED) {
            if (!admin && !owner) {
                throw new AccessDeniedException("Access denied");
            }
            if (complaint.getStatus() != ComplaintStatus.RESOLVED && complaint.getStatus() != ComplaintStatus.CLOSED) {
                throw new IllegalArgumentException("Only resolved complaints can be reopened");
            }
            assignmentClient.reopenAssignment(id);
        } else if (status == ComplaintStatus.CLOSED) {
            if (!admin && !owner) throw new AccessDeniedException("Access denied");
            if (complaint.getStatus() != ComplaintStatus.RESOLVED) {
                throw new IllegalArgumentException("Only resolved complaints can be closed");
            }
            AssignmentResponseDTO assignment = assignmentClient.getAssignmentByComplaintId(id);
            if (assignment == null || assignment.getId() == null || assignment.getEmployeeId() == null) {
                throw new IllegalStateException("A resolved complaint must have an active assignment record");
            }
            assignmentClient.updateAssignmentStatus(assignment.getId(), "CLOSED", assignment.getEmployeeId());
        } else if (requester.getRole() != com.smartservice.backend.entity.Role.ADMIN
                && requester.getRole() != com.smartservice.backend.entity.Role.EMPLOYEE) {
            throw new AccessDeniedException("Access denied");
        }
        if (status == ComplaintStatus.CLOSED && requester.getRole() == com.smartservice.backend.entity.Role.EMPLOYEE) {
            throw new AccessDeniedException("Only an administrator or complaint owner may close a complaint");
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
            case ASSIGNED -> complaint.getStatus() == ComplaintStatus.OPEN || complaint.getStatus() == ComplaintStatus.REOPENED;
            case IN_PROGRESS -> complaint.getStatus() == ComplaintStatus.ASSIGNED || complaint.getStatus() == ComplaintStatus.REOPENED;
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
