package com.smartservice.backend.service;

import com.smartservice.backend.dto.AssignmentResponseDTO;
import com.smartservice.backend.dto.AutoAssignmentRequestDTO;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.util.Arrays;
import java.util.List;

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
        this.restClient = builder.build();
    }

    public AssignmentResponseDTO autoAssign(
            Long complaintId,
            String department) {

        AutoAssignmentRequestDTO request =
                new AutoAssignmentRequestDTO(
                        complaintId,
                        department);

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

    public AssignmentResponseDTO updateAssignmentStatus(
            Long assignmentId,
            String status
    ) {

        return secure(restClient
                .put()
                .uri(
                        assignmentServiceUrl
                                + "/api/assignments/"
                                + assignmentId
                                + "/status"
                )
                .body(java.util.Map.of("status", status)))
                .retrieve()
                .body(AssignmentResponseDTO.class);
    }

    public AssignmentResponseDTO reopenAssignment(long complaintId) {
        return secure(restClient.post()
                .uri(assignmentServiceUrl + "/api/assignments/complaint/" + complaintId + "/reopen"))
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
}
