package com.smartservice.backend.dto;

public class AssignmentResponseDTO {

    private Long id;
    private Long complaintId;
    private Integer employeeId;
    private String status;
    private long lastAppliedLifecycleVersion;
    private String lastAppliedIdempotencyKey;
    private String lastAppliedCommand;
    private EmployeeResponseDTO employee;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getComplaintId() {
        return complaintId;
    }

    public void setComplaintId(Long complaintId) {
        this.complaintId = complaintId;
    }

    public Integer getEmployeeId() {
        return employeeId;
    }

    public void setEmployeeId(Integer employeeId) {
        this.employeeId = employeeId;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public long getLastAppliedLifecycleVersion() { return lastAppliedLifecycleVersion; }
    public void setLastAppliedLifecycleVersion(long version) { this.lastAppliedLifecycleVersion = version; }
    public String getLastAppliedIdempotencyKey() { return lastAppliedIdempotencyKey; }
    public void setLastAppliedIdempotencyKey(String key) { this.lastAppliedIdempotencyKey = key; }
    public String getLastAppliedCommand() { return lastAppliedCommand; }
    public void setLastAppliedCommand(String command) { this.lastAppliedCommand = command; }

    public EmployeeResponseDTO getEmployee() {
        return employee;
    }

    public void setEmployee(EmployeeResponseDTO employee) {
        this.employee = employee;
    }

    public static class EmployeeResponseDTO {

        private Integer id;
        private String name;
        private String email;
        private String department;
        private String designation;
        private Boolean isAvailable;
        private String createdAt;

        public Integer getId() {
            return id;
        }

        public void setId(Integer id) {
            this.id = id;
        }

        public String getName() {
            return name;
        }

        public void setName(String name) {
            this.name = name;
        }

        public String getEmail() {
            return email;
        }

        public void setEmail(String email) {
            this.email = email;
        }

        public String getDepartment() {
            return department;
        }

        public void setDepartment(String department) {
            this.department = department;
        }

        public String getDesignation() {
            return designation;
        }

        public void setDesignation(String designation) {
            this.designation = designation;
        }

        public Boolean getIsAvailable() {
            return isAvailable;
        }

        public void setIsAvailable(Boolean isAvailable) {
            this.isAvailable = isAvailable;
        }

        public String getCreatedAt() {
            return createdAt;
        }

        public void setCreatedAt(String createdAt) {
            this.createdAt = createdAt;
        }
    }
}
