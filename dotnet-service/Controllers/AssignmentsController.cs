using dotnet_service.Data;
using dotnet_service.DTOs;
using dotnet_service.Models;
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
        var employee = await _context.Employees
            .FromSqlInterpolated($"SELECT * FROM \"Employees\" WHERE \"Id\" = {request.EmployeeId} FOR UPDATE")
            .FirstOrDefaultAsync();

        if (employee == null)
        {
            return NotFound(new
            {
                message = "Employee not found"
            });
        }

        var existingAssignment = await _context.Assignments
            .AnyAsync(a => a.ComplaintId == request.ComplaintId);

        if (existingAssignment)
        {
            return Ok(await _context.Assignments.Include(a => a.Employee).AsNoTracking().FirstAsync(a => a.ComplaintId == request.ComplaintId));
        }

        if (!employee.IsAvailable)
        {
            return BadRequest(new { message = "Employee is currently unavailable" });
        }

        var assignment = new Assignment
        {
            ComplaintId = request.ComplaintId,
            EmployeeId = request.EmployeeId,
            Status = "ASSIGNED"
        };

        _context.Assignments.Add(assignment);

        // Employee is no longer available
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

    // POST: api/assignments/auto
    [HttpPost("auto")]
    public async Task<IActionResult> AutoAssign(
        AutoAssignmentRequest request
    )
    {
        // Check whether complaint is already assigned
        var existingAssignment = await _context.Assignments
            .AnyAsync(a => a.ComplaintId == request.ComplaintId);

        if (existingAssignment)
        {
            return Ok(await _context.Assignments.Include(a => a.Employee).AsNoTracking().FirstAsync(a => a.ComplaintId == request.ComplaintId));
        }

        // Find an available employee from the requested department
        await using var transaction = await _context.Database.BeginTransactionAsync(System.Data.IsolationLevel.Serializable);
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
            Status = "ASSIGNED"
        };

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

    [HttpPost("complaint/{complaintId}/reopen")]
    public async Task<IActionResult> ReopenByComplaint(long complaintId)
    {
        var assignment = await _context.Assignments
            .Include(a => a.Employee)
            .FirstOrDefaultAsync(a => a.ComplaintId == complaintId);
        if (assignment == null)
        {
            return NotFound(new { message = "Assignment not found for this complaint" });
        }
        if (assignment.Status != "COMPLETED" && assignment.Status != "CLOSED")
        {
            return Conflict(new { message = "Only completed or closed assignments can be reopened" });
        }

        await using var transaction = await _context.Database.BeginTransactionAsync(System.Data.IsolationLevel.Serializable);
        var employee = await _context.Employees
            .FromSqlInterpolated($"SELECT * FROM \"Employees\" WHERE \"Id\" = {assignment.EmployeeId} FOR UPDATE")
            .FirstOrDefaultAsync();
        if (employee == null || !employee.IsAvailable)
        {
            var availableEmployee = await _context.Employees
                .FromSqlInterpolated($"SELECT * FROM \"Employees\" WHERE \"Department\" = {assignment.Employee!.Department} AND \"IsAvailable\" = TRUE ORDER BY \"Id\" FOR UPDATE SKIP LOCKED LIMIT 1")
                .FirstOrDefaultAsync();
            if (availableEmployee == null)
            {
                return Conflict(new { message = "No available employee to resume this complaint" });
            }
            assignment.EmployeeId = availableEmployee.Id;
            employee = availableEmployee;
        }
        if (employee.Id != assignment.EmployeeId)
        {
            var previousEmployee = await _context.Employees
                .FromSqlInterpolated($"SELECT * FROM \"Employees\" WHERE \"Id\" = {assignment.EmployeeId} FOR UPDATE")
                .FirstOrDefaultAsync();
            if (previousEmployee != null) previousEmployee.IsAvailable = true;
        }
        assignment.Status = "IN_PROGRESS";
        employee.IsAvailable = false;
        await _context.SaveChangesAsync();
        await transaction.CommitAsync();
        return Ok(assignment);
    }

    // PUT: api/assignments/{id}/status
    [HttpPut("{id}/status")]
    public async Task<IActionResult> UpdateAssignmentStatus(
        int id,
        UpdateAssignmentStatusRequest request
    )
    {
        var assignment =
            await _context.Assignments
                .Include(a => a.Employee)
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

        if (request.EmployeeId != assignment.EmployeeId)
        {
            return Forbid();
        }

        var allowedStatuses = new[]
        {
            "ASSIGNED",
            "IN_PROGRESS",
            "COMPLETED",
            "CLOSED"
        };

        if (!allowedStatuses.Contains(request.Status))
        {
            return BadRequest(new
            {
                message = "Invalid assignment status"
            });
        }

        var currentStatus = assignment.Status;
        var allowedTransition = currentStatus == request.Status || currentStatus switch
        {
            "ASSIGNED" => request.Status == "IN_PROGRESS" || request.Status == "CLOSED",
            "IN_PROGRESS" => request.Status == "COMPLETED" || request.Status == "CLOSED",
            "COMPLETED" => request.Status == "CLOSED",
            _ => false
        };
        if (!allowedTransition)
        {
            return Conflict(new { message = "Invalid assignment status transition" });
        }
        // Employee becomes available when assignment is completed or closed
        if (request.Status == "COMPLETED" ||
            request.Status == "CLOSED")
        {
            if (assignment.Employee != null)
            {
                assignment.Employee.IsAvailable = true;
            }
        }
        else
        {
            if (assignment.Employee != null)
            {
                assignment.Employee.IsAvailable = false;
            }
        }

        await using var transaction = await _context.Database.BeginTransactionAsync(System.Data.IsolationLevel.Serializable);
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
        await _context.SaveChangesAsync();
        await transaction.CommitAsync();

        return Ok(assignment);
    }
}
