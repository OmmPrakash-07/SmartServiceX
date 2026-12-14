namespace dotnet_service.Services;

public static class AssignmentStatusTransitionPolicy
{
    public static bool CanTransition(string currentStatus, string requestedStatus)
    {
        var current = currentStatus.Trim().ToUpperInvariant();
        var requested = requestedStatus.Trim().ToUpperInvariant();

        return current == requested || current switch
        {
            "ASSIGNED" => requested is "IN_PROGRESS" or "CLOSED",
            "IN_PROGRESS" => requested is "COMPLETED" or "CLOSED",
            "COMPLETED" => requested is "CLOSED" or "IN_PROGRESS",
            "CLOSED" => requested == "IN_PROGRESS",
            _ => false
        };
    }
}
