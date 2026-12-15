using dotnet_service.Data;
using dotnet_service.DTOs;
using dotnet_service.Models;
using dotnet_service.Services;
using Microsoft.AspNetCore.Mvc;
using Microsoft.EntityFrameworkCore;

namespace dotnet_service.Controllers;

[ApiController]
[Route("api/assignments")]
public class AssignmentsController : ControllerBase
{
    private readonly SmartServiceDbContext _context;

    public AssignmentsController(
        SmartServiceDbContext context
    )
    {
        _context = context;
    }

    // POST: api/assignments
    [HttpPost]
    public async Task<IActionResult> CreateAssignment(
        CreateAssignmentRequest request
    )
    {
        await using var transaction = await _context.Database.BeginTransactionAsync(System.Data.IsolationLevel.Serializable);
        var assignment = await LockAssignment(request.ComplaintId);
        var stale = CheckVersion(assignment, request.LifecycleVersion, request.IdempotencyKey);
        if (stale != null)
        {
            if (assignment != null && request.LifecycleVersion == assignment.LastAppliedLifecycleVersion
                && assignment.LastAppliedIdempotencyKey == request.IdempotencyKey
                && (assignment.LastAppliedCommand == "MANUAL" || assignment.LastAppliedCommand == "ASSIGNED"))
                return await ReplayAssignment(request.ComplaintId);
            return stale;
        }

        return await ReassignLocked(assignment, request.ComplaintId, request.EmployeeId, request.LifecycleVersion, request.IdempotencyKey, "MANUAL");
    }

    // POST: api/assignments/auto
    [HttpPost("auto")]
    public async Task<IActionResult> AutoAssign(
        AutoAssignmentRequest request
    )
    {
        await using var transaction = await _context.Database.BeginTransactionAsync(System.Data.IsolationLevel.Serializable);
        var existing = await LockAssignment(request.ComplaintId);
        var stale = CheckVersion(existing, request.LifecycleVersion, request.IdempotencyKey);
        if (stale != null)
        {
            if (existing != null && request.LifecycleVersion == existing.LastAppliedLifecycleVersion
                && existing.LastAppliedIdempotencyKey == request.IdempotencyKey
                && (existing.LastAppliedCommand == request.Status.ToUpperInvariant() || (request.EmployeeId.HasValue && existing.LastAppliedCommand == "MANUAL")))
                return await ReplayAssignment(request.ComplaintId);
            return stale;
        }
        if (existing != null)
        {
            var command = request.EmployeeId.HasValue ? "MANUAL" : request.Status.ToUpperInvariant();
            if (existing.LastAppliedLifecycleVersion == request.LifecycleVersion)
                return existing.LastAppliedIdempotencyKey == request.IdempotencyKey && existing.LastAppliedCommand == command
                    ? await ReplayAssignment(request.ComplaintId)
                    : new ConflictObjectResult(new { stale = true, message = "Lifecycle version belongs to another command" });
            if (request.LifecycleVersion < existing.LastAppliedLifecycleVersion)
                return new ConflictObjectResult(new { stale = true, message = "Stale complaint lifecycle version" });
            if (request.EmployeeId.HasValue && !string.Equals(request.Status, "ASSIGNED", StringComparison.OrdinalIgnoreCase))
                return new ConflictObjectResult(new { message = "Employee selection is only valid for assignment commands" });
            if (request.EmployeeId == null && request.Status.Equals("ASSIGNED", StringComparison.OrdinalIgnoreCase))
                return existing.LastAppliedCommand == "ASSIGNED" && existing.LastAppliedIdempotencyKey == request.IdempotencyKey
                    ? await ReplayAssignment(request.ComplaintId)
                    : new ConflictObjectResult(new { message = "Assignment already exists" });
            if (request.EmployeeId.HasValue)
            {
                return await ReassignLocked(existing, request.ComplaintId, request.EmployeeId.Value, request.LifecycleVersion, request.IdempotencyKey, "MANUAL");
            }
            if ("REOPENED".Equals(request.Status, StringComparison.OrdinalIgnoreCase))
                return await ReopenLocked(existing, request.LifecycleVersion, request.IdempotencyKey);
            if ("CLOSED".Equals(request.Status, StringComparison.OrdinalIgnoreCase))
                return await ApplyStatusLocked(existing, "CLOSED", request.LifecycleVersion, request.IdempotencyKey);
            return new ConflictObjectResult(new { message = "Assignment already exists; reassignment requires an employee id" });
        }

        var employee = await _context.Employees
            .FromSqlInterpolated($"SELECT * FROM \"Employees\" WHERE \"Department\" = {request.Department} AND \"IsAvailable\" = TRUE ORDER BY \"Id\" FOR UPDATE SKIP LOCKED LIMIT 1")
            .FirstOrDefaultAsync();

        if (employee == null)
        {
            return NotFound(new
            {
                message = "No available employee found for this department"
            });
        }

        var assignment = new Assignment
        {
            ComplaintId = request.ComplaintId,
            EmployeeId = employee.Id,
            Status = request.Status
        };

        ApplyVersion(assignment, request.LifecycleVersion, request.IdempotencyKey);
        assignment.LastAppliedCommand = request.Status.ToUpperInvariant();

        _context.Assignments.Add(assignment);

        // Employee becomes unavailable
        employee.IsAvailable = false;

        try
        {
            await _context.SaveChangesAsync();
            await transaction.CommitAsync();
        }
        catch (DbUpdateException)
        {
            await transaction.RollbackAsync();
            return Conflict(new { message = "Complaint or employee was assigned concurrently; retry the request" });
        }

        return CreatedAtAction(
            nameof(GetAssignment),
            new { id = assignment.Id },
            assignment
        );
    }

    private async Task<IActionResult> ReopenLocked(Assignment assignment, long version, string key)
    {
        if (assignment.Status != "COMPLETED" && assignment.Status != "CLOSED")
            return new ConflictObjectResult(new { message = "Only completed or closed assignments can be reopened" });
        var previousEmployeeId = assignment.EmployeeId;
        var employee = await _context.Employees.FromSqlInterpolated($"SELECT * FROM \"Employees\" WHERE \"Id\" = {previousEmployeeId} FOR UPDATE").FirstOrDefaultAsync();
        if (employee == null || !employee.IsAvailable)
        {
            var department = assignment.Employee?.Department;
            if (department == null) return new ConflictObjectResult(new { message = "No available employee to resume this complaint" });
            employee = await _context.Employees.FromSqlInterpolated($"SELECT * FROM \"Employees\" WHERE \"Department\" = {department} AND \"IsAvailable\" = TRUE ORDER BY \"Id\" FOR UPDATE SKIP LOCKED LIMIT 1").FirstOrDefaultAsync();
            if (employee == null) return new ConflictObjectResult(new { message = "No available employee to resume this complaint" });
            var previous = await _context.Employees.FromSqlInterpolated($"SELECT * FROM \"Employees\" WHERE \"Id\" = {previousEmployeeId} FOR UPDATE").FirstOrDefaultAsync();
            if (previous != null) previous.IsAvailable = !await _context.Assignments.AnyAsync(a => a.EmployeeId == previousEmployeeId && a.Id != assignment.Id && (a.Status == "ASSIGNED" || a.Status == "IN_PROGRESS"));
            assignment.EmployeeId = employee.Id;
            assignment.Employee = employee;
        }
        assignment.Status = "IN_PROGRESS";
        employee.IsAvailable = false;
        ApplyVersion(assignment, version, key);
        assignment.LastAppliedCommand = "REOPENED";
        await _context.SaveChangesAsync();
        await _context.Database.CommitTransactionAsync();
        return new OkObjectResult(assignment);
    }

    private async Task<IActionResult> ApplyStatusLocked(Assignment assignment, string status, long version, string key)
    {
        var employee = await _context.Employees.FromSqlInterpolated($"SELECT * FROM \"Employees\" WHERE \"Id\" = {assignment.EmployeeId} FOR UPDATE").FirstOrDefaultAsync();
        if (employee == null) return new ConflictObjectResult(new { message = "Employee not found" });
        if (!AssignmentStatusTransitionPolicy.CanTransition(assignment.Status, status))
            return new ConflictObjectResult(new { message = "Invalid assignment status transition" });
        assignment.Status = status;
        ApplyVersion(assignment, version, key);
        assignment.LastAppliedCommand = status;
        employee.IsAvailable = !await _context.Assignments.AnyAsync(a => a.EmployeeId == employee.Id && a.Id != assignment.Id && (a.Status == "ASSIGNED" || a.Status == "IN_PROGRESS"));
        await _context.SaveChangesAsync();
        await _context.Database.CommitTransactionAsync();
        return new OkObjectResult(assignment);
    }

    private async Task<Assignment?> LockAssignment(long complaintId)
    {
        var assignment = await _context.Assignments
            .FromSqlInterpolated($"SELECT * FROM \"Assignments\" WHERE \"ComplaintId\" = {complaintId} FOR UPDATE")
            .FirstOrDefaultAsync();
        if (assignment != null) await _context.Entry(assignment).Reference(a => a.Employee).LoadAsync();
        return assignment;
    }

    private async Task<IActionResult> ReplayAssignment(long complaintId) => Ok(await _context.Assignments
        .Include(a => a.Employee).AsNoTracking().FirstAsync(a => a.ComplaintId == complaintId));

    private async Task<IActionResult> ReassignLocked(Assignment? assignment, long complaintId, int employeeId, long version, string key, string command)
    {
        var employeeIds = assignment == null ? new[] { employeeId } : new[] { assignment.EmployeeId, employeeId }.Distinct().Order().ToArray();
        var locked = new Dictionary<int, Employee>();
        foreach (var id in employeeIds)
        {
            var employee = await _context.Employees
                .FromSqlInterpolated($"SELECT * FROM \"Employees\" WHERE \"Id\" = {id} FOR UPDATE")
                .FirstOrDefaultAsync();
            if (employee != null) locked[id] = employee;
        }
        if (!locked.TryGetValue(employeeId, out var target)) return new NotFoundObjectResult(new { message = "Employee not found" });
        return await ApplyManualLocked(complaintId, employeeId, version, key, assignment, target, command);
    }

    private async Task<IActionResult> ApplyManualLocked(long complaintId, int employeeId, long version, string key, Assignment? assignment, Employee target, string command)
    {
        if (assignment != null)
        {
            if (version == assignment.LastAppliedLifecycleVersion)
                return assignment.LastAppliedIdempotencyKey == key && assignment.LastAppliedCommand == command
                    ? await ReplayAssignment(complaintId)
                    : new ConflictObjectResult(new { stale = true, message = "Lifecycle version belongs to another command" });
            if (version < assignment.LastAppliedLifecycleVersion)
                return new ConflictObjectResult(new { stale = true, message = "Stale complaint lifecycle version" });
            if (assignment.EmployeeId != employeeId && !target.IsAvailable)
                return new BadRequestObjectResult(new { message = "Employee is currently unavailable" });
            if (assignment.EmployeeId != employeeId)
            {
                var previous = await _context.Employees.FromSqlInterpolated($"SELECT * FROM \"Employees\" WHERE \"Id\" = {assignment.EmployeeId} FOR UPDATE").FirstOrDefaultAsync();
                if (previous != null) previous.IsAvailable = !await _context.Assignments.AnyAsync(a => a.EmployeeId == previous.Id && a.Id != assignment.Id && (a.Status == "ASSIGNED" || a.Status == "IN_PROGRESS"));
                target.IsAvailable = false;
                assignment.EmployeeId = employeeId;
                assignment.Employee = target;
            }
            assignment.Status = "ASSIGNED";
        }
        else
        {
            if (!target.IsAvailable) return new BadRequestObjectResult(new { message = "Employee is currently unavailable" });
            assignment = new Assignment { ComplaintId = complaintId, EmployeeId = employeeId, Status = "ASSIGNED" };
            _context.Assignments.Add(assignment);
            target.IsAvailable = false;
        }
        ApplyVersion(assignment, version, key);
        assignment.LastAppliedCommand = command;
        try
        {
            await _context.SaveChangesAsync();
            await _context.Database.CommitTransactionAsync();
        }
        catch (DbUpdateException)
        {
            await _context.Database.RollbackTransactionAsync();
            return new ConflictObjectResult(new { message = "Complaint or employee was assigned concurrently; retry the request" });
        }
        return new OkObjectResult(assignment);
    }

    private static IActionResult? CheckVersion(Assignment? assignment, long version, string idempotencyKey)
    {
        if (version < 1 || string.IsNullOrWhiteSpace(idempotencyKey))
            return new BadRequestObjectResult(new { message = "LifecycleVersion and IdempotencyKey are required" });
        if (assignment == null)
            return version == 1 ? null : new ConflictObjectResult(new { gap = true, expectedVersion = 1, message = "Missing initial assignment event" });
        if (version < assignment.LastAppliedLifecycleVersion)
            return new ConflictObjectResult(new { stale = true, message = "Stale complaint lifecycle version" });
        if (version == assignment.LastAppliedLifecycleVersion)
            return new ConflictObjectResult(new { stale = true, message = "Lifecycle version already applied" });
        if (version > assignment.LastAppliedLifecycleVersion + 1)
            return new ConflictObjectResult(new { gap = true, expectedVersion = assignment.LastAppliedLifecycleVersion + 1, message = "Lifecycle event gap; apply the missing event first" });
        return null;
    }

    private static void ApplyVersion(Assignment assignment, long version, string idempotencyKey)
    {
        assignment.LastAppliedLifecycleVersion = version;
        assignment.LastAppliedIdempotencyKey = idempotencyKey;
    }

    // GET: api/assignments
    [HttpGet]
    public async Task<IActionResult> GetAssignments()
    {
        var assignments =
            await _context.Assignments
                .Include(a => a.Employee)
                .AsNoTracking()
                .ToListAsync();

        return Ok(assignments);
    }

    [HttpGet("employee/{employeeId:int}")]
    public async Task<IActionResult> GetByEmployee(int employeeId)
    {
        var assignments = await _context.Assignments.Include(a => a.Employee)
            .AsNoTracking().Where(a => a.EmployeeId == employeeId).ToListAsync();
        return Ok(assignments);
    }

    // GET: api/assignments/{id}
    [HttpGet("{id}")]
    public async Task<IActionResult> GetAssignment(
        int id
    )
    {
        var assignment =
            await _context.Assignments
                .Include(a => a.Employee)
                .AsNoTracking()
                .FirstOrDefaultAsync(
                    a => a.Id == id
                );

        if (assignment == null)
        {
            return NotFound(new
            {
                message = "Assignment not found"
            });
        }

        return Ok(assignment);
    }

    // GET: api/assignments/complaint/{complaintId}
    [HttpGet("complaint/{complaintId}")]
    public async Task<IActionResult> GetByComplaintId(
        long complaintId
    )
    {
        var assignment =
            await _context.Assignments
                .Include(a => a.Employee)
                .AsNoTracking()
                .FirstOrDefaultAsync(
                    a => a.ComplaintId == complaintId
                );

        if (assignment == null)
        {
            return NotFound(new
            {
                message = "Assignment not found for this complaint"
            });
        }

        return Ok(assignment);
    }

    // PUT: api/assignments/{id}/status
    [HttpPut("{id}/status")]
    public async Task<IActionResult> UpdateAssignmentStatus(
        int id,
        UpdateAssignmentStatusRequest request
    )
    {
        await using var transaction = await _context.Database.BeginTransactionAsync(System.Data.IsolationLevel.Serializable);
        var assignment = await _context.Assignments.FirstOrDefaultAsync(a => a.Id == id);

        if (assignment == null)
        {
            return NotFound(new
            {
                message = "Assignment not found"
            });
        }

        var locked = await LockAssignment(assignment.ComplaintId);
        if (locked == null || locked.Id != assignment.Id)
            return new ConflictObjectResult(new { stale = true, message = "Assignment changed concurrently" });
        assignment = locked;

        if (request.ComplaintId != assignment.ComplaintId)
            return BadRequest(new { message = "Complaint id does not match assignment" });
        var stale = CheckVersion(assignment, request.LifecycleVersion, request.IdempotencyKey);
        if (stale != null)
        {
            if (request.LifecycleVersion == assignment.LastAppliedLifecycleVersion
                && assignment.LastAppliedIdempotencyKey == request.IdempotencyKey
                && assignment.LastAppliedCommand == request.Status.ToUpperInvariant())
                return await ReplayAssignment(assignment.ComplaintId);
            return stale;
        }
        if (request.EmployeeId != assignment.EmployeeId)
        {
            return Forbid();
        }

        var allowedStatuses = new[] { "ASSIGNED", "IN_PROGRESS", "COMPLETED", "CLOSED" };
        if (!allowedStatuses.Contains(request.Status, StringComparer.OrdinalIgnoreCase))
        {
            return BadRequest(new
            {
                message = "Invalid assignment status"
            });
        }

        var allowedIdempotent = string.Equals(assignment.Status, request.Status, StringComparison.OrdinalIgnoreCase);
        if (!allowedIdempotent && !AssignmentStatusTransitionPolicy.CanTransition(assignment.Status, request.Status))
        {
            return Conflict(new { message = "Invalid assignment status transition" });
        }
        var lockedEmployee = await _context.Employees
            .FromSqlInterpolated($"SELECT * FROM \"Employees\" WHERE \"Id\" = {assignment.EmployeeId} FOR UPDATE")
            .FirstOrDefaultAsync();
        if (lockedEmployee == null) return Conflict();
        if (request.Status == "COMPLETED" || request.Status == "CLOSED")
        {
            lockedEmployee.IsAvailable = !await _context.Assignments.AnyAsync(a =>
                a.EmployeeId == assignment.EmployeeId && a.Id != assignment.Id &&
                (a.Status == "ASSIGNED" || a.Status == "IN_PROGRESS"));
        }
        else
        {
            lockedEmployee.IsAvailable = false;
        }
        assignment.Status = request.Status;
        ApplyVersion(assignment, request.LifecycleVersion, request.IdempotencyKey);
        assignment.LastAppliedCommand = request.Status.ToUpperInvariant();
        await _context.SaveChangesAsync();
        await transaction.CommitAsync();

        return Ok(assignment);
    }
}
