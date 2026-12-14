package com.smartservice.backend.service;

import com.smartservice.backend.dto.AssignmentResponseDTO;
import com.smartservice.backend.dto.ComplaintClassificationResponseDTO;
import com.smartservice.backend.dto.ComplaintCreateRequestDTO;
import com.smartservice.backend.dto.ComplaintResponseDTO;
import com.smartservice.backend.dto.UserResponseDTO;
import com.smartservice.backend.entity.Complaint;
import com.smartservice.backend.entity.ComplaintStatus;
import com.smartservice.backend.entity.OutboxEvent;
import com.smartservice.backend.entity.Priority;
import com.smartservice.backend.entity.User;
import com.smartservice.backend.repository.ComplaintRepository;
import com.smartservice.backend.repository.UserRepository;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.beans.factory.annotation.Autowired;
import java.util.UUID;

import java.util.List;

@Service
public class ComplaintService {

    private final ComplaintRepository complaintRepository;
    private final UserRepository userRepository;
    private final AssignmentClient assignmentClient;
    private final DepartmentMappingService departmentMappingService;
    private final ClassificationClient classificationClient;
    private final ComplaintOutboxService complaintOutboxService;
    private final OutboxWorker outboxWorker;

    @Autowired
    public ComplaintService(
            ComplaintRepository complaintRepository,
            UserRepository userRepository,
            AssignmentClient assignmentClient,
            DepartmentMappingService departmentMappingService,
            ClassificationClient classificationClient,
            ComplaintOutboxService complaintOutboxService,
            OutboxWorker outboxWorker
    ) {
        this.complaintRepository = complaintRepository;
        this.userRepository = userRepository;
        this.assignmentClient = assignmentClient;
        this.departmentMappingService = departmentMappingService;
        this.classificationClient = classificationClient;
        this.complaintOutboxService = complaintOutboxService;
        this.outboxWorker = outboxWorker;
    }

    public ComplaintService(ComplaintRepository complaintRepository, UserRepository userRepository,
            AssignmentClient assignmentClient, DepartmentMappingService departmentMappingService,
            ClassificationClient classificationClient) {
        this(complaintRepository, userRepository, assignmentClient, departmentMappingService, classificationClient, null, null);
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

    @Transactional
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
                    complaintOutboxService.ensureAssignmentEvent(existingComplaint, department);
                }
                return mapToDTO(complaintRepository.findByIdWithUser(existingComplaint.getId()).orElse(existingComplaint));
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
        String department = departmentMappingService.getDepartment(classification.getCategory());
        var created = complaintOutboxService.create(user, request.getTitle(), request.getDescription(), classification, idempotencyKey, department);
        Complaint savedComplaint = complaintRepository.findByIdWithUser(created.complaintId())
                .orElseThrow(() -> new IllegalStateException("Created complaint is not readable"));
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

    @Transactional
    public ComplaintResponseDTO updateStatus(
            Long id,
            ComplaintStatus status,
            String email
    ) {

        Complaint complaint = complaintOutboxService != null ? complaintOutboxService.getComplaint(id) : getComplaintEntityById(id);
        User requester = userRepository.findByEmail(email).orElseThrow();
        boolean admin = requester.getRole() == com.smartservice.backend.entity.Role.ADMIN;
        boolean owner = complaint.getUser().getId().equals(requester.getId());
        if (status == ComplaintStatus.REOPENED) {
            if (!admin && !owner) throw new AccessDeniedException("Access denied");
        } else if (status == ComplaintStatus.CLOSED) {
            if (!admin && !owner) throw new AccessDeniedException("Access denied");
            if (complaint.getStatus() != ComplaintStatus.RESOLVED) {
                throw new IllegalArgumentException("Only resolved complaints can be closed");
            }
            AssignmentResponseDTO assignment = assignmentClient.getAssignmentByComplaintId(id);
            if (assignment == null || assignment.getId() == null || assignment.getEmployeeId() == null) {
                throw new IllegalStateException("A resolved complaint must have an active assignment record");
            }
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
          case RESOLVED -> complaint.getStatus() == ComplaintStatus.IN_PROGRESS;
            case ASSIGNED -> complaint.getStatus() == ComplaintStatus.OPEN || complaint.getStatus() == ComplaintStatus.REOPENED;
            default -> false;
        });
        if (!valid) {
            throw new IllegalArgumentException("Invalid complaint status transition");
        }
        String eventType = OutboxEvent.LIFECYCLE;
        var eventId = complaintOutboxService.transition(id, complaint.getStatus(), status,
                eventType, java.util.Map.of("status", status.name(), "sourceStatus", complaint.getStatus().name(), "department", departmentMappingService.getDepartment(complaint.getCategory()), "idempotencyKey", UUID.randomUUID().toString()));
        if (outboxWorker != null) outboxWorker.process(eventId);
        Complaint updatedComplaint = complaintOutboxService.getComplaint(id);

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
        String department = departmentMappingService.getDepartment(complaint.getCategory());
        complaint.setStatus(status);
        complaint.setAggregateVersion(complaint.getAggregateVersion() + 1);
        var saved = complaintRepository.save(complaint);
        if (ComplaintStatus.ASSIGNED == status && complaintOutboxService != null) {
            complaintOutboxService.ensureAssignmentEvent(saved, department);
        }
        return mapToDTO(saved);
    }

    @Transactional
    public AssignmentResponseDTO assignManually(Long complaintId, Integer employeeId) {
        Complaint complaint = complaintOutboxService.getComplaint(complaintId);
        if (complaint.getStatus() != ComplaintStatus.OPEN && complaint.getStatus() != ComplaintStatus.REOPENED)
            throw new IllegalArgumentException("Only open or reopened complaints can be assigned");
        String department = departmentMappingService.getDepartment(complaint.getCategory());
        String key = UUID.randomUUID().toString();
        var eventId = complaintOutboxService.transition(complaintId, complaint.getStatus(), ComplaintStatus.ASSIGNED,
                OutboxEvent.DESIRED_ASSIGNMENT, java.util.Map.of("department", department, "status", "ASSIGNED", "sourceStatus", complaint.getStatus().name(), "employeeId", employeeId.toString(), "manual", "true", "idempotencyKey", key));
        outboxWorker.process(eventId);
        return assignmentClient.getAssignmentByComplaintId(complaintId);
    }

    @Transactional
    public AssignmentResponseDTO applyAssignmentTransition(Long complaintId, ComplaintStatus target, Long assignmentId, Integer employeeId) {
        Complaint complaint = complaintOutboxService.getComplaint(complaintId);
        if (complaint.getStatus() == target) return assignmentClient.getAssignmentByComplaintId(complaintId);
        ComplaintStatus expected = target == ComplaintStatus.IN_PROGRESS ? ComplaintStatus.ASSIGNED :
                target == ComplaintStatus.RESOLVED ? ComplaintStatus.IN_PROGRESS : ComplaintStatus.RESOLVED;
        if (complaint.getStatus() != expected) throw new IllegalArgumentException("Invalid complaint lifecycle transition");
        String department = departmentMappingService.getDepartment(complaint.getCategory());
        String key = UUID.randomUUID().toString();
        var eventId = complaintOutboxService.transition(complaintId, expected, target, "LIFECYCLE",
                java.util.Map.of("department", department, "status", target.name(), "sourceStatus", expected.name(), "employeeId", employeeId.toString(), "idempotencyKey", key));
        outboxWorker.process(eventId);
        return assignmentClient.getAssignmentByComplaintId(complaintId);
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
