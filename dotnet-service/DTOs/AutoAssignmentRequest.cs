using System.ComponentModel.DataAnnotations;

namespace dotnet_service.DTOs;

public class AutoAssignmentRequest
{
    [Required]
    public long ComplaintId { get; set; }

    [Required]
    public string Department { get; set; } = string.Empty;

    [Required]
    public long LifecycleVersion { get; set; }

    [Required]
    [MaxLength(100)]
    public string IdempotencyKey { get; set; } = string.Empty;

    public string Status { get; set; } = "ASSIGNED";

    public int? EmployeeId { get; set; }
}
