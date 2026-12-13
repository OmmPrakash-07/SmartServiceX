using dotnet_service.Data;
using dotnet_service.DTOs;
using dotnet_service.Models;
using Microsoft.AspNetCore.Mvc;
using Microsoft.EntityFrameworkCore;

namespace dotnet_service.Controllers;

[ApiController]
[Route("api/employees")]
public class EmployeesController : ControllerBase
{
    private readonly SmartServiceDbContext _context;

    public EmployeesController(
        SmartServiceDbContext context
    )
    {
        _context = context;
    }

    [HttpPost]
    [Consumes("application/json")]
    public async Task<IActionResult> CreateEmployee(
        CreateEmployeeRequest request
    )
    {
        bool emailExists =
            await _context.Employees
                .AnyAsync(e => e.Email == request.Email);

        if (emailExists)
        {
            return Conflict(new
            {
                message = "Employee email already exists"
            });
        }

        var employee = new Employee
        {
            Name = request.Name,
            Email = request.Email,
            Department = request.Department,
            Designation = request.Designation
        };

        _context.Employees.Add(employee);

        await _context.SaveChangesAsync();

        return CreatedAtAction(
            nameof(GetEmployee),
            new { id = employee.Id },
            employee
        );
    }

    [HttpGet]
    public async Task<IActionResult> GetEmployees()
    {
        var employees =
            await _context.Employees
                .AsNoTracking()
                .ToListAsync();

        return Ok(employees);
    }

    [HttpGet("{id}")]
    public async Task<IActionResult> GetEmployee(
        int id
    )
    {
        var employee =
            await _context.Employees
                .AsNoTracking()
                .FirstOrDefaultAsync(e => e.Id == id);

        if (employee == null)
        {
            return NotFound(new
            {
                message = "Employee not found"
            });
        }

        return Ok(employee);
    }

    [HttpPut("{id}/availability")]
    public async Task<IActionResult> UpdateAvailability(
    int id,
    [FromBody] UpdateAvailabilityRequest request)
    {
        await using var transaction = await _context.Database.BeginTransactionAsync(System.Data.IsolationLevel.Serializable);
        var employee = await _context.Employees
            .FromSqlInterpolated($"SELECT * FROM \"Employees\" WHERE \"Id\" = {id} FOR UPDATE")
            .FirstOrDefaultAsync();

        if (employee == null)
        {
            return NotFound(new
            {
                message = "Employee not found"
            });
        }

        if (request.IsAvailable)
        {
            var hasActiveAssignment = await _context.Assignments.AnyAsync(a =>
                a.EmployeeId == id && (a.Status == "ASSIGNED" || a.Status == "IN_PROGRESS"));
            if (hasActiveAssignment)
            {
                return Conflict(new { message = "Complete active assignments before becoming available" });
            }
        }

        employee.IsAvailable = request.IsAvailable;

        await _context.SaveChangesAsync();
        await transaction.CommitAsync();

        return Ok(employee);
    }

    public sealed record UpdateAvailabilityRequest(bool IsAvailable);
}
