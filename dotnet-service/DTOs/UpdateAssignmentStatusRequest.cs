using System.ComponentModel.DataAnnotations;

namespace dotnet_service.DTOs;

public class UpdateAssignmentStatusRequest
{
    [Required]
    public string Status { get; set; } = string.Empty;
    [Required]
    public int EmployeeId { get; set; }

    [Required]
    public long ComplaintId { get; set; }

    [Required]
    public long LifecycleVersion { get; set; }

    [Required]
    [MaxLength(100)]
    public string IdempotencyKey { get; set; } = string.Empty;
}
