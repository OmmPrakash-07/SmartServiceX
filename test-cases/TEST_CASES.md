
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
| SEC-09 | Request a protected Java route using the former generated Basic credential | 401; Boot's generated fallback user is not configured |
| SEC-10 | Edit `/api/users/me` with a forged role or another user ID | Only the current principal's permitted profile fields change |
| SEC-11 | Change password with an incorrect current password | Request rejected; password and token version remain unchanged |
| SEC-12 | Change email to another account's address | 409; no profile change |
| SEC-13 | Employee availability update references another employee | No employee ID is accepted; current linked employee only |
| SEC-14 | Employee requests available while active assignment exists | 409; active work must finish first |

## Workflow cases

| ID | Scenario | Expected result |
| --- | --- | --- |
| WF-01 | Create complaint with classifier and available employee | Complaint classification saved; assignment created; complaint becomes ASSIGNED — verified through disposable live APIs |
| WF-02 | Employee starts then completes work | Assignment IN_PROGRESS/COMPLETED and complaint IN_PROGRESS/RESOLVED — verified through disposable live APIs |
| WF-03 | Owner requests reopen after resolution | Complaint and assignment are reopened consistently — verified through disposable live APIs |
| WF-04 | No employee is available | Complaint remains visible with retryable/unassigned outcome — not exercised in Phase 4 |
| UI-01 | Exercise each route, form, action and API error state in browser | No dead controls; errors and loading states are visible |
| UI-02 | Refresh the Admin Dashboard | Requests complete with an AbortSignal or without cancellation; click events are not treated as request signals |
| WF-05 | Rapidly submit the same complaint form | Duplicate clicks are blocked and the request uses one idempotency key |
| WF-06 | Owner closes a resolved complaint | .NET assignment becomes CLOSED and Java complaint becomes CLOSED — verified through disposable live APIs |
| UI-03 | Owner accepts or rejects a resolution | Close and reopen actions show progress, outcome and API errors |
| UI-04 | Admin manages complaints and assignments | Admin list shows all complaints; open/reopened complaint can be manually assigned or reassigned to an available employee — API reassignment verified; browser flow unverified |

## Current executable regression coverage

- Java: `JwtAuthenticationFilterTest` rejects invalid JWTs and token roles that no longer match the database; `ComplaintOwnershipTest` rejects cross-user complaint reads.
- Python: `python-service/tests/test_classifier.py` checks classification, missing internal token and validation failures. Run with `pytest` from `python-service` after installing `requirements.txt`.
- Java profile/security regression suite: 17 tests pass; .NET suite: 10 tests pass; Python: 3 tests pass in the service container; PHP syntax passes in CI; npm audit previously reported zero advisories; frontend lint/build pass.
- Live profile API and anonymous protected-route browser checks pass. Full authenticated role journeys, employee-linked availability, UI-03 and UI-04 remain unverified. See [E2E_TEST_REPORT.md](../E2E_TEST_REPORT.md).
