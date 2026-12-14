package com.smartservice.backend.service;

import com.smartservice.backend.dto.AssignmentResponseDTO;
import com.smartservice.backend.dto.AutoAssignmentRequestDTO;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.time.Duration;

@Service
public class AssignmentClient {

    private final RestClient restClient;

    @Value("${assignment.service.url}")
    private String assignmentServiceUrl;

    @Value("${internal.service.token:}")
    private String internalToken;

    private RestClient.RequestHeadersSpec<?> secure(RestClient.RequestHeadersSpec<?> request) {
        if (internalToken == null || internalToken.isBlank()) {
            throw new IllegalStateException("INTERNAL_SERVICE_TOKEN must be configured");
        }
        return request.header("X-Internal-Service-Token", internalToken);
    }

    public AssignmentClient(RestClient.Builder builder) {
        var requestFactory = new org.springframework.http.client.SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(Duration.ofSeconds(3));
        requestFactory.setReadTimeout(Duration.ofSeconds(5));
        this.restClient = builder.requestFactory(requestFactory).build();
    }

    public AssignmentResponseDTO autoAssign(
            Long complaintId,
            String department,
            long lifecycleVersion,
            String idempotencyKey,
            String status,
            Integer employeeId) {

        AutoAssignmentRequestDTO request =
                new AutoAssignmentRequestDTO(
                        complaintId,
                        department, lifecycleVersion, idempotencyKey, status, employeeId);

        return secure(restClient
                .post()
                .uri(
                        assignmentServiceUrl
                                + "/api/assignments/auto"
                )
                .body(request))
                .retrieve()
                .body(AssignmentResponseDTO.class);
    }

    public AssignmentResponseDTO applyLifecycle(long complaintId, long version, String key, String status,
            Integer employeeId, String department) {
        if ("REOPENED".equals(status) || "CLOSED".equals(status)) {
            AutoAssignmentRequestDTO command = new AutoAssignmentRequestDTO(complaintId, department, version, key, status, null);
            return secure(restClient.post().uri(assignmentServiceUrl + "/api/assignments/auto").body(command))
                    .retrieve().body(AssignmentResponseDTO.class);
        }
        if ("ASSIGNED".equals(status)) {
            AutoAssignmentRequestDTO command = new AutoAssignmentRequestDTO(complaintId, department, version, key, status, employeeId);
            return secure(restClient.post().uri(assignmentServiceUrl + "/api/assignments/auto").body(command))
                    .retrieve().body(AssignmentResponseDTO.class);
        }
        AssignmentResponseDTO current = getAssignmentByComplaintId(complaintId);
        if (current == null || current.getId() == null || current.getEmployeeId() == null)
            throw new IllegalStateException("Assignment required for lifecycle transition");
        String assignmentStatus = "RESOLVED".equals(status) ? "COMPLETED" : status;
        return updateAssignmentStatus(current.getId(), assignmentStatus, current.getEmployeeId(), complaintId, version, key);
    }

    public AssignmentResponseDTO getAssignmentByComplaintId(
            Long complaintId) {

        return secure(restClient
                .get()
                .uri(
                        assignmentServiceUrl
                                + "/api/assignments/complaint/"
                                + complaintId
                ))
                .retrieve()
                .body(AssignmentResponseDTO.class);
    }

    public AssignmentResponseDTO getAssignmentByComplaintIdFromId(Long assignmentId) {
        return secure(restClient.get()
                .uri(assignmentServiceUrl + "/api/assignments/" + assignmentId))
                .retrieve()
                .body(AssignmentResponseDTO.class);
    }

    /*
     * Get all assignments from the .NET Assignment Service.
     */
    public List<AssignmentResponseDTO> getAllAssignments() {

        AssignmentResponseDTO[] assignments =
                secure(restClient
                        .get()
                        .uri(
                                assignmentServiceUrl
                                        + "/api/assignments"
                        ))
                        .retrieve()
                        .body(AssignmentResponseDTO[].class);

        if (assignments == null) {
            return List.of();
        }

        return Arrays.asList(assignments);
    }

    public List<AssignmentResponseDTO> getAssignmentsByEmployee(Integer employeeId) {
        AssignmentResponseDTO[] assignments = secure(restClient.get()
                .uri(assignmentServiceUrl + "/api/assignments/employee/" + employeeId))
                .retrieve().body(AssignmentResponseDTO[].class);
        return assignments == null ? List.of() : Arrays.asList(assignments);
    }

    public AssignmentResponseDTO updateAssignmentStatus(
            Long assignmentId,
            String status,
            Integer employeeId,
            Long complaintId,
            long lifecycleVersion,
            String idempotencyKey
    ) {

        return secure(restClient
                .put()
                .uri(
                        assignmentServiceUrl
                                + "/api/assignments/"
                                + assignmentId
                                + "/status"
                )
                .body(Map.of("status", status, "employeeId", employeeId, "lifecycleVersion", lifecycleVersion, "idempotencyKey", idempotencyKey, "complaintId", complaintId)))
                .retrieve()
                .body(AssignmentResponseDTO.class);
    }

    public AssignmentResponseDTO assignManually(Long complaintId, Integer employeeId, long lifecycleVersion, String idempotencyKey) {
        return secure(restClient.post()
                .uri(assignmentServiceUrl + "/api/assignments")
                .body(java.util.Map.of("complaintId", complaintId, "employeeId", employeeId, "lifecycleVersion", lifecycleVersion, "idempotencyKey", idempotencyKey)))
                .retrieve()
                .body(AssignmentResponseDTO.class);
    }

    public List<AssignmentResponseDTO.EmployeeResponseDTO> getAllEmployees() {

        AssignmentResponseDTO.EmployeeResponseDTO[] employees =
                secure(restClient
                        .get()
                        .uri(assignmentServiceUrl + "/api/employees"))
                        .retrieve()
                        .body(AssignmentResponseDTO.EmployeeResponseDTO[].class);

        if (employees == null) {
            return List.of();
        }

        return Arrays.asList(employees);
    }

    public AssignmentResponseDTO.EmployeeResponseDTO getEmployee(Integer employeeId) {
        return secure(restClient.get().uri(assignmentServiceUrl + "/api/employees/" + employeeId))
                .retrieve().body(AssignmentResponseDTO.EmployeeResponseDTO.class);
    }

    public AssignmentResponseDTO.EmployeeResponseDTO updateAvailability(Integer employeeId, boolean isAvailable) {
        return secure(restClient.put().uri(assignmentServiceUrl + "/api/employees/" + employeeId + "/availability")
                .body(Map.of("isAvailable", isAvailable)))
                .retrieve().body(AssignmentResponseDTO.EmployeeResponseDTO.class);
    }
}
