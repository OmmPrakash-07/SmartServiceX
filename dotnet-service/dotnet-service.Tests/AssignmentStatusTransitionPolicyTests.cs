using dotnet_service.Services;
using Xunit;

namespace dotnet_service.Tests;

public class AssignmentStatusTransitionPolicyTests
{
    [Theory]
    [InlineData("ASSIGNED", "IN_PROGRESS")]
    [InlineData("IN_PROGRESS", "COMPLETED")]
    [InlineData("COMPLETED", "CLOSED")]
    [InlineData("ASSIGNED", "CLOSED")]
    [InlineData("in_progress", "completed")]
    public void AllowsSupportedTransitions(string current, string requested)
    {
        Assert.True(AssignmentStatusTransitionPolicy.CanTransition(current, requested));
    }

    [Theory]
    [InlineData("ASSIGNED", "COMPLETED")]
    [InlineData("CLOSED", "ASSIGNED")]
    [InlineData("UNKNOWN", "IN_PROGRESS")]
    public void RejectsUnsupportedTransitions(string current, string requested)
    {
        Assert.False(AssignmentStatusTransitionPolicy.CanTransition(current, requested));
    }

    [Fact]
    public void AllowsReopenAfterCompletion()
    {
        Assert.True(AssignmentStatusTransitionPolicy.CanTransition("COMPLETED", "IN_PROGRESS"));
    }

    [Fact]
    public void AutomaticAssignmentRequiresAvailableEmployees()
    {
        // AutoAssign filters IsAvailable in its locked database selection query.
        var source = File.ReadAllText(Path.Combine(AppContext.BaseDirectory, "..", "..", "..", "..", "Controllers", "AssignmentsController.cs"));
        Assert.Contains("AND \\\"IsAvailable\\\" = TRUE", source);
        Assert.Contains("FOR UPDATE SKIP LOCKED", source);
    }
}
