package com.smartservice.backend.dto;

public class AutoAssignmentRequestDTO {

    private Long complaintId;
    private String department;
    private long lifecycleVersion;
    private String idempotencyKey;
    private String status = "ASSIGNED";
    private Integer employeeId;

    public AutoAssignmentRequestDTO() {
    }

    public AutoAssignmentRequestDTO(Long complaintId, String department) {
        this.complaintId = complaintId;
        this.department = department;
    }

    public AutoAssignmentRequestDTO(Long complaintId, String department, long lifecycleVersion,
            String idempotencyKey, String status, Integer employeeId) {
        this(complaintId, department);
        this.lifecycleVersion = lifecycleVersion;
        this.idempotencyKey = idempotencyKey;
        this.status = status;
        this.employeeId = employeeId;
    }

    public Long getComplaintId() {
        return complaintId;
    }

    public void setComplaintId(Long complaintId) {
        this.complaintId = complaintId;
    }

    public String getDepartment() {
        return department;
    }

    public void setDepartment(String department) {
        this.department = department;
    }

    public long getLifecycleVersion() { return lifecycleVersion; }
    public void setLifecycleVersion(long lifecycleVersion) { this.lifecycleVersion = lifecycleVersion; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public void setIdempotencyKey(String idempotencyKey) { this.idempotencyKey = idempotencyKey; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public Integer getEmployeeId() { return employeeId; }
    public void setEmployeeId(Integer employeeId) { this.employeeId = employeeId; }
}
