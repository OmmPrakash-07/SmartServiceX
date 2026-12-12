
## Security regression cases

| ID | Scenario | Expected result |
| --- | --- | --- |
| SEC-01 | Request Java API with missing/invalid bearer token | Protected endpoints return 401 |
| SEC-02 | USER creates a complaint while providing another user's ID | Request body/URL cannot select owner; authenticated account owns the complaint |
| SEC-03 | USER reads or lists another user's complaint | 403; own complaint remains readable |
| SEC-04 | USER changes/deletes a complaint status | 403 |
| SEC-05 | EMPLOYEE updates assignment status through Java gateway | Authorized employee/admin only; valid transition synchronizes complaint state |
| SEC-06 | Call .NET or classifier without internal token | 401 |
| SEC-07 | Concurrently auto-assign the same complaint or employee | At most one assignment succeeds; no employee receives concurrent active assignments |
| SEC-08 | Start Java without JWT_SECRET | Startup fails rather than using a built-in signing secret |

## Workflow cases to verify in an integrated environment

| ID | Scenario | Expected result |
| --- | --- | --- |
| WF-01 | Create complaint with classifier and available employee | Complaint classification saved; assignment created; complaint becomes ASSIGNED |
| WF-02 | Employee starts then completes work | Assignment IN_PROGRESS/COMPLETED and complaint IN_PROGRESS/RESOLVED |
| WF-03 | Owner requests reopen after resolution | Complaint and assignment are reopened/reassigned consistently |
| WF-04 | No employee is available | Complaint remains visible with retryable/unassigned outcome |
| UI-01 | Exercise each route, form, action and API error state in browser | No dead controls; errors and loading states are visible |
