param(
    [Parameter(Mandatory = $true)][string]$ApiBaseUrl,
    [Parameter(Mandatory = $true)][string]$DatabaseContainer,
    [Parameter(Mandatory = $true)][string]$DatabaseName,
    [Parameter(Mandatory = $true)][string]$DatabaseUser,
    [Parameter(Mandatory = $true)][string]$ComposeFile,
    [string]$EnvironmentFile,
    [Parameter(Mandatory = $true)][string]$ComposeProject,
    [string]$DotNetApiBaseUrl = 'http://localhost:18100',
    [string]$InternalServiceToken = $env:INTERNAL_SERVICE_TOKEN
)

$ErrorActionPreference = 'Stop'
$script:passed = 0
$script:failed = 0
$script:supportsSkipHttpErrorCheck = (Get-Command Invoke-WebRequest).Parameters.ContainsKey('SkipHttpErrorCheck')
$apiRoot = $ApiBaseUrl.TrimEnd('/')

function Assert-Check([bool]$Condition, [string]$Name, [string]$Details = '') {
    if (-not $Condition) {
        $script:failed++
        throw "FAIL: $Name $Details"
    }
    $script:passed++
    Write-Host "PASS: $Name"
}

function Convert-HttpErrorResponse($Exception) {
    $response = $Exception.Response
    if ($null -eq $response) { throw $Exception }
    $content = if ($Exception.ErrorDetails -and $Exception.ErrorDetails.Message) { $Exception.ErrorDetails.Message } else { '' }
    if (-not $content -and $response.Content -is [string]) {
        $content = $response.Content
    } elseif (-not $content -and $null -ne $response.Content -and $response.Content.PSObject.Methods['ReadAsStringAsync']) {
        try { $content = $response.Content.ReadAsStringAsync().GetAwaiter().GetResult() } catch { $content = '' }
    } elseif (-not $content -and $response.PSObject.Methods['GetResponseStream']) {
        try {
            $reader = New-Object System.IO.StreamReader($response.GetResponseStream())
            $content = $reader.ReadToEnd()
            $reader.Dispose()
        } catch { $content = '' }
    }
    $parsed = $null
    if ($content) { try { $parsed = $content | ConvertFrom-Json } catch {} }
    return [PSCustomObject]@{ Status = [int]$response.StatusCode; Body = $parsed }
}

function Invoke-Api([string]$Method, [string]$Path, [string]$Token = $null, $Body = $null) {
    $headers = @{}
    if ($Token) { $headers.Authorization = "Bearer $Token" }
    $params = @{ Uri = "$apiRoot$Path"; Method = $Method; Headers = $headers; TimeoutSec = 15; UseBasicParsing = $true }
    if ($null -ne $Body) {
        $params.ContentType = 'application/json'
        $params.Body = ConvertTo-Json -InputObject $Body -Depth 20 -Compress
    }
    if ($script:supportsSkipHttpErrorCheck) { $params.SkipHttpErrorCheck = $true }
    try {
        $response = Invoke-WebRequest @params
        $parsed = $null
        if ($response.Content) { $parsed = $response.Content | ConvertFrom-Json }
        return [PSCustomObject]@{ Status = [int]$response.StatusCode; Body = $parsed }
    } catch {
        return Convert-HttpErrorResponse $_.Exception
    }
}

function Invoke-DotNetApi([string]$Method, [string]$Path, $Body = $null) {
    if ([string]::IsNullOrWhiteSpace($InternalServiceToken)) { throw 'INTERNAL_SERVICE_TOKEN is required for service-boundary checks.' }
    $headers = @{ 'X-Internal-Service-Token' = $InternalServiceToken }
    $params = @{ Uri = "$($DotNetApiBaseUrl.TrimEnd('/'))$Path"; Method = $Method; Headers = $headers; TimeoutSec = 15; UseBasicParsing = $true }
    if ($null -ne $Body) {
        $params.ContentType = 'application/json'
        $params.Body = ConvertTo-Json -InputObject $Body -Depth 20 -Compress
    }
    if ($script:supportsSkipHttpErrorCheck) { $params.SkipHttpErrorCheck = $true }
    try {
        $response = Invoke-WebRequest @params
        $parsed = $null
        if ($response.Content) { $parsed = $response.Content | ConvertFrom-Json }
        return [PSCustomObject]@{ Status = [int]$response.StatusCode; Body = $parsed }
    } catch {
        return Convert-HttpErrorResponse $_.Exception
    }
}

function Invoke-TestSql([string]$Sql) {
    $encodedSql = [Convert]::ToBase64String([System.Text.Encoding]::UTF8.GetBytes($Sql))
    $command = "printf '%s' '$encodedSql' | base64 -d | psql -X -q -v ON_ERROR_STOP=1 -U $DatabaseUser -d $DatabaseName -At"
    $result = & docker exec $DatabaseContainer sh -lc $command
    if ($LASTEXITCODE -ne 0) { throw 'Disposable PostgreSQL fixture/query failed.' }
    return (($result | Out-String).Trim())
}

function New-TestAccount([string]$Role) {
    $suffix = [Guid]::NewGuid().ToString('N')
    $email = "phase5-$suffix@example.test"
    $password = "Phase5-$suffix-A1!"
    $created = Invoke-Api POST '/api/users' $null @{ name = "Phase 5 $Role"; email = $email; password = $password; role = 'USER' }
    if ($created.Status -ne 201) { throw "Test account registration returned HTTP $($created.Status)." }
    if ($Role -ne 'USER') {
        [void](Invoke-TestSql "UPDATE users SET role='$Role' WHERE email='$email'")
    }
    $login = Invoke-Api POST '/api/users/login' $null @{ email = $email; password = $password }
    if ($login.Status -ne 200 -or -not $login.Body.token) { throw 'Test account login failed.' }
    return [PSCustomObject]@{ Email = $email; Password = $password; Token = $login.Body.token; UserId = [long]$login.Body.userId }
}

function New-DeadComplaint([string]$OwnerToken, [string]$OwnerEmail) {
    $key = [Guid]::NewGuid().ToString()
    $created = Invoke-Api POST '/api/complaints' $OwnerToken @{
        title = "Phase 5 recovery fixture $key"
        description = 'Disposable integration fixture for an explicitly blocked reconciliation decision.'
        category = 'technical support'
        priority = 'MEDIUM'
    }
    if ($created.Status -ne 201) { throw "Complaint fixture creation returned HTTP $($created.Status)." }
    $id = [long]$created.Body.id
    $changed = Invoke-TestSql "UPDATE outbox_events SET status='DEAD',attempts=1,claimed_until=NULL,failure_reason='disposable integration fixture' WHERE complaint_id=$id RETURNING id"
    if ([string]::IsNullOrWhiteSpace($changed)) { throw 'Complaint fixture has no durable outbox event.' }
    return $id
}

function New-TestEmployee([string]$Department) {
    $suffix = [Guid]::NewGuid().ToString('N')
    $email = "phase5-$suffix@example.test"
    $sql = 'INSERT INTO "Employees" ("Name","Email","Department","Designation","IsAvailable","CreatedAt") VALUES (' +
        "'Phase 5 Fixture','$email','$Department','Technician',true,now()) RETURNING " + '"Id"'
    $id = Invoke-TestSql $sql
    return [int]$id
}

function Wait-SqlValue([string]$Sql, [string]$Expected, [string]$Name, [int]$TimeoutSeconds = 45) {
    $deadline = [DateTime]::UtcNow.AddSeconds($TimeoutSeconds)
    $actual = ''
    while ([DateTime]::UtcNow -lt $deadline) {
        $actual = Invoke-TestSql $Sql
        if ($actual -eq $Expected) { return $actual }
        Start-Sleep -Milliseconds 200
    }
    throw "$Name timed out; current disposable DB value was '$actual'."
}

function New-Proposal([long]$ComplaintId, [string]$RequesterToken, [string]$RequesterIdempotencyKey) {
    $preview = Invoke-Api GET "/api/admin/recovery/events/complaints/$ComplaintId/preview" $RequesterToken
    if ($preview.Status -ne 200 -or -not $preview.Body.stateFingerprint) { throw 'Admin preview failed.' }
    $body = @{ previewFingerprint = $preview.Body.stateFingerprint; reason = 'Automated disposable reliability fixture'; idempotencyKey = $RequesterIdempotencyKey }
    $proposal = Invoke-Api POST "/api/admin/recovery/events/complaints/$ComplaintId/proposals" $RequesterToken $body
    if ($proposal.Status -ne 201) { throw "Proposal creation returned HTTP $($proposal.Status)." }
    return [PSCustomObject]@{ Preview = $preview.Body; Operation = $proposal.Body; IdempotencyKey = $RequesterIdempotencyKey }
}

function Invoke-ConcurrentRequests([string]$PathA, [string]$TokenA, [string]$PathB, [string]$TokenB) {
    $barrier = Join-Path ([System.IO.Path]::GetTempPath()) ("phase5-barrier-" + [Guid]::NewGuid().ToString('N'))
    $worker = {
        param($Api, $Path, $Token, $Barrier)
        $deadline = [DateTime]::UtcNow.AddSeconds(10)
        while (-not (Test-Path -LiteralPath $Barrier)) {
            if ([DateTime]::UtcNow -ge $deadline) { throw 'Concurrency barrier timed out.' }
            Start-Sleep -Milliseconds 10
        }
        try {
            $params = @{ Uri = "$Api$Path"; Method = 'POST'; Headers = @{ Authorization = "Bearer $Token" }; TimeoutSec = 15; UseBasicParsing = $true }
            if ((Get-Command Invoke-WebRequest).Parameters.ContainsKey('SkipHttpErrorCheck')) { $params.SkipHttpErrorCheck = $true }
            $r = Invoke-WebRequest @params
            return [int]$r.StatusCode
        } catch {
            if ($_.Exception.Response) { return [int]$_.Exception.Response.StatusCode }
            throw
        }
    }
    $jobA = Start-Job -ScriptBlock $worker -ArgumentList $apiRoot,$PathA,$TokenA,$barrier
    $jobB = Start-Job -ScriptBlock $worker -ArgumentList $apiRoot,$PathB,$TokenB,$barrier
    try {
        New-Item -ItemType File -Path $barrier -Force | Out-Null
        $done = Wait-Job @($jobA,$jobB) -Timeout 25
        if ($done.Count -ne 2) { throw 'Concurrent API requests exceeded the bounded timeout.' }
        $codes = @((Receive-Job $jobA),(Receive-Job $jobB))
        return $codes
    } finally {
        Remove-Job @($jobA,$jobB) -Force -ErrorAction SilentlyContinue
        Remove-Item -LiteralPath $barrier -Force -ErrorAction SilentlyContinue
    }
}

$owner = New-TestAccount 'USER'
$requester = New-TestAccount 'ADMIN'
$approver = New-TestAccount 'ADMIN'
$alternateApprover = New-TestAccount 'ADMIN'
$employee = New-TestAccount 'EMPLOYEE'

$unauth = Invoke-Api GET '/api/admin/recovery/events/dead'
$userDenied = Invoke-Api GET '/api/admin/recovery/events/dead' $owner.Token
$employeeDenied = Invoke-Api GET '/api/admin/recovery/events/dead' $employee.Token
Assert-Check ($unauth.Status -eq 401 -and $userDenied.Status -eq 403 -and $employeeDenied.Status -eq 403) 'admin-only authorization (401/403)'

$complaint = New-DeadComplaint $owner.Token $owner.Email
$proposal = New-Proposal $complaint $requester.Token ([Guid]::NewGuid().ToString())
$unauthPreview = Invoke-Api GET "/api/admin/recovery/events/complaints/$complaint/preview"
$userPreview = Invoke-Api GET "/api/admin/recovery/events/complaints/$complaint/preview" $owner.Token
$employeePreview = Invoke-Api GET "/api/admin/recovery/events/complaints/$complaint/preview" $employee.Token
$userProposal = Invoke-Api POST "/api/admin/recovery/events/complaints/$complaint/proposals" $owner.Token @{ previewFingerprint = $proposal.Preview.stateFingerprint; reason = 'unauthorized'; idempotencyKey = [Guid]::NewGuid().ToString() }
Assert-Check ($unauthPreview.Status -eq 401 -and $userPreview.Status -eq 403 -and $employeePreview.Status -eq 403 -and $userProposal.Status -eq 403) 'preview and proposal reject non-admin callers'
$proposalRetry = Invoke-Api POST "/api/admin/recovery/events/complaints/$complaint/proposals" $requester.Token @{ previewFingerprint = $proposal.Preview.stateFingerprint; reason = 'Automated disposable reliability fixture'; idempotencyKey = $proposal.IdempotencyKey }
Assert-Check ($proposalRetry.Status -eq 201 -and $proposalRetry.Body.operationId -eq $proposal.Operation.operationId) 'proposal retry is idempotent'
$operationId = $proposal.Operation.operationId
$selfApproval = Invoke-Api POST "/api/admin/recovery/events/operations/$operationId/approve" $requester.Token
$approved = Invoke-Api POST "/api/admin/recovery/events/operations/$operationId/approve" $approver.Token
$repeatApproval = Invoke-Api POST "/api/admin/recovery/events/operations/$operationId/approve" $requester.Token
$executed = Invoke-Api POST "/api/admin/recovery/events/operations/$operationId/execute" $approver.Token
$repeatExecution = Invoke-Api POST "/api/admin/recovery/events/operations/$operationId/execute" $approver.Token
Assert-Check ($selfApproval.Status -eq 403 -and $approved.Status -eq 200 -and $repeatApproval.Status -eq 403) 'two-admin approval and proposer denial'
Assert-Check ($executed.Status -eq 200 -and $executed.Body.state -eq 'BLOCKED_MANUAL' -and $repeatExecution.Status -eq 200) 'blocked hold and duplicate execution'
Assert-Check ($approved.Body.approvingAdminId -eq $approver.UserId -and $approved.Body.approvedAt -and $executed.Body.executingAdminId -eq $approver.UserId -and $executed.Body.idempotencyKeyFingerprint -match '^[0-9a-f]{64}$' -and -not ($executed.Body.PSObject.Properties.Name -contains 'idempotencyKey')) 'audit actor/time and key fingerprint recorded safely'
$terminalApproval = Invoke-Api POST "/api/admin/recovery/events/operations/$operationId/approve" $approver.Token
Assert-Check ($terminalApproval.Status -eq 409) 'terminal operation reapproval rejected'
$history = Invoke-Api GET "/api/admin/recovery/events/complaints/$complaint/history" $requester.Token
Assert-Check ($history.Status -eq 200 -and $history.Body.Count -eq 1) 'durable operation audit history'
$unchanged = Invoke-TestSql "SELECT c.status||':'||c.aggregate_version||':'||o.status FROM complaints c JOIN outbox_events o ON o.complaint_id=c.id WHERE c.id=$complaint"
$assignmentCount = Invoke-TestSql ('SELECT count(*) FROM "Assignments" WHERE "ComplaintId"=' + $complaint)
Assert-Check ($unchanged -eq 'OPEN:1:DEAD' -and $assignmentCount -eq '0') 'manual hold preserves Java, .NET and DEAD event state'

$staleApprovalComplaint = New-DeadComplaint $owner.Token $owner.Email
$staleApproval = New-Proposal $staleApprovalComplaint $requester.Token ([Guid]::NewGuid().ToString())
[void](Invoke-TestSql "UPDATE complaints SET aggregate_version=aggregate_version+1 WHERE id=$staleApprovalComplaint")
$staleApprovalResult = Invoke-Api POST "/api/admin/recovery/events/operations/$($staleApproval.Operation.operationId)/approve" $approver.Token
Assert-Check ($staleApprovalResult.Status -eq 409 -and $staleApprovalResult.Body.state -eq 'CANCELLED' -and $staleApprovalResult.Body.lastFailureCategory -eq 'PREVIEW_STALE') 'stale preview rejected at approval' "HTTP $($staleApprovalResult.Status); response $($staleApprovalResult.Body | ConvertTo-Json -Compress -Depth 8)"

$staleExecutionComplaint = New-DeadComplaint $owner.Token $owner.Email
$staleExecution = New-Proposal $staleExecutionComplaint $requester.Token ([Guid]::NewGuid().ToString())
[void](Invoke-Api POST "/api/admin/recovery/events/operations/$($staleExecution.Operation.operationId)/approve" $approver.Token)
[void](Invoke-TestSql "UPDATE complaints SET aggregate_version=aggregate_version+1 WHERE id=$staleExecutionComplaint")
$staleExecutionResult = Invoke-Api POST "/api/admin/recovery/events/operations/$($staleExecution.Operation.operationId)/execute" $approver.Token
Assert-Check ($staleExecutionResult.Status -eq 409 -and $staleExecutionResult.Body.state -eq 'CANCELLED' -and $staleExecutionResult.Body.lastFailureCategory -eq 'STATE_CHANGED_BEFORE_EXECUTION') 'state change rejected at execution' "HTTP $($staleExecutionResult.Status); response $($staleExecutionResult.Body | ConvertTo-Json -Compress -Depth 8)"

$approvalRaceComplaint = New-DeadComplaint $owner.Token $owner.Email
$approvalRace = New-Proposal $approvalRaceComplaint $requester.Token ([Guid]::NewGuid().ToString())
$approvalCodes = Invoke-ConcurrentRequests "/api/admin/recovery/events/operations/$($approvalRace.Operation.operationId)/approve" $approver.Token "/api/admin/recovery/events/operations/$($approvalRace.Operation.operationId)/approve" $alternateApprover.Token
$approvalState = Invoke-Api GET "/api/admin/recovery/events/operations/$($approvalRace.Operation.operationId)" $requester.Token
Assert-Check ($approvalCodes.Count -eq 2 -and @($approvalCodes | Where-Object { $_ -ne 200 }).Count -eq 0 -and $approvalState.Body.state -eq 'APPROVED' -and @($approver.UserId,$alternateApprover.UserId) -contains $approvalState.Body.approvingAdminId) 'concurrent administrator approvals serialize to one approval'

$cancelRaceComplaint = New-DeadComplaint $owner.Token $owner.Email
$cancelRace = New-Proposal $cancelRaceComplaint $requester.Token ([Guid]::NewGuid().ToString())
$cancelCodes = Invoke-ConcurrentRequests "/api/admin/recovery/events/operations/$($cancelRace.Operation.operationId)/approve" $approver.Token "/api/admin/recovery/events/operations/$($cancelRace.Operation.operationId)/cancel" $alternateApprover.Token
$cancelState = Invoke-Api GET "/api/admin/recovery/events/operations/$($cancelRace.Operation.operationId)" $requester.Token
Assert-Check ($cancelCodes.Count -eq 2 -and $cancelState.Body.state -eq 'CANCELLED' -and $cancelCodes -contains 200) 'approval/cancellation race has one terminal outcome'

$restartOperation = $operationId
$composeArgs = @('-p', $ComposeProject, '-f', $ComposeFile)
if ($EnvironmentFile) { $composeArgs = @('--env-file', $EnvironmentFile) + $composeArgs }
$composeArgs += @('restart', 'backend')
& docker compose @composeArgs | Out-Null
if ($LASTEXITCODE -ne 0) { throw 'Disposable Java service restart failed.' }
$ready = $false
$deadline = [DateTime]::UtcNow.AddSeconds(90)
while (-not $ready -and [DateTime]::UtcNow -lt $deadline) {
    try { $ready = (Invoke-WebRequest -Uri "$apiRoot/actuator/health" -TimeoutSec 3 -UseBasicParsing).StatusCode -eq 200 } catch { Start-Sleep -Milliseconds 250 }
}
if (-not $ready) { throw 'Java service failed to recover within 90 seconds.' }
$afterRestart = Invoke-Api GET "/api/admin/recovery/events/operations/$restartOperation" $approver.Token
Assert-Check ($afterRestart.Status -eq 200 -and $afterRestart.Body.state -eq 'BLOCKED_MANUAL') 'manual hold survives Java restart'

$departments = @('Technical Support','Finance','Customer Support','IT Support','Operations')
$employeesByDepartment = @{}
foreach ($department in $departments) {
    $employeesByDepartment[$department] = @((New-TestEmployee $department),(New-TestEmployee $department),(New-TestEmployee $department))
}
$env:OUTBOX_INITIAL_DELAY_MS = '1000'
$composeArgs = @('-p', $ComposeProject, '-f', $ComposeFile)
if ($EnvironmentFile) { $composeArgs = @('--env-file', $EnvironmentFile) + $composeArgs }
$composeArgs += @('up','-d','--force-recreate','backend','--wait','--wait-timeout','90')
& docker compose @composeArgs | Out-Null
if ($LASTEXITCODE -ne 0) { throw 'Could not start the current-source outbox worker in the disposable stack.' }
$fullLifecycle = Invoke-Api POST '/api/complaints' $owner.Token @{
    title = 'Phase 5 end-to-end lifecycle integration fixture'
    description = 'A disposable service reliability test for assignment, progress, resolution, close, reopen and reassignment.'
    category = 'technical support'
    priority = 'MEDIUM'
}
if ($fullLifecycle.Status -ne 201) { throw "Lifecycle complaint creation returned HTTP $($fullLifecycle.Status)." }
$lifecycleComplaintId = [long]$fullLifecycle.Body.id
$stateSql = 'SELECT concat_ws(chr(58),c.status,c.aggregate_version::text,o.status,a."Status",a."LastAppliedLifecycleVersion"::text) FROM complaints c JOIN outbox_events o ON o.complaint_id=c.id AND o.aggregate_version=c.aggregate_version JOIN "Assignments" a ON a."ComplaintId"=c.id WHERE c.id=' + $lifecycleComplaintId
[void](Wait-SqlValue $stateSql 'ASSIGNED:1:COMPLETED:ASSIGNED:1' 'initial outbox assignment')
$assignmentView = Invoke-Api GET "/api/complaints/$lifecycleComplaintId/assignment" $owner.Token
if ($assignmentView.Status -ne 200 -or -not $assignmentView.Body.employeeId) { throw 'Java did not return the downstream assignment after v1 delivery.' }
[void](Invoke-TestSql ('UPDATE users SET employee_id=' + $assignmentView.Body.employeeId + " WHERE email='$($employee.Email)'"))
$employeeLogin = Invoke-Api POST '/api/users/login' $null @{ email = $employee.Email; password = $employee.Password }
if ($employeeLogin.Status -ne 200) { throw 'Linked employee could not authenticate.' }

$progress = Invoke-Api PUT "/api/complaints/$lifecycleComplaintId/status" $employeeLogin.Body.token @{ status = 'IN_PROGRESS' }
Assert-Check ($progress.Status -eq 200) 'employee progress transition reaches both services'
[void](Wait-SqlValue $stateSql 'IN_PROGRESS:2:COMPLETED:IN_PROGRESS:2' 'in-progress lifecycle event')
$resolved = Invoke-Api PUT "/api/complaints/$lifecycleComplaintId/status" $employeeLogin.Body.token @{ status = 'RESOLVED' }
Assert-Check ($resolved.Status -eq 200) 'resolution transition reaches both services' "HTTP $($resolved.Status); body $($resolved.Body | ConvertTo-Json -Compress -Depth 8)"
[void](Wait-SqlValue $stateSql 'RESOLVED:3:COMPLETED:COMPLETED:3' 'resolved lifecycle event')
$closed = Invoke-Api PUT "/api/complaints/$lifecycleComplaintId/status" $owner.Token @{ status = 'CLOSED' }
Assert-Check ($closed.Status -eq 200) 'owner closure reaches both services'
[void](Wait-SqlValue $stateSql 'CLOSED:4:COMPLETED:CLOSED:4' 'closed lifecycle event')
$reopened = Invoke-Api PUT "/api/complaints/$lifecycleComplaintId/status" $owner.Token @{ status = 'REOPENED' }
Assert-Check ($reopened.Status -eq 200) 'owner reopen reaches both services'
[void](Wait-SqlValue $stateSql 'REOPENED:5:COMPLETED:IN_PROGRESS:5' 'reopened lifecycle event')

$currentAssignment = Invoke-Api GET "/api/complaints/$lifecycleComplaintId/assignment" $owner.Token
$departmentName = $currentAssignment.Body.employee.department
$oldEmployee = [int]$currentAssignment.Body.employeeId
$replacementEmployee = $employeesByDepartment[$departmentName] | Where-Object { $_ -ne $oldEmployee } | Select-Object -First 1
if (-not $replacementEmployee) { throw 'No available replacement fixture employee was created.' }
$reassigned = Invoke-Api POST '/api/assignments' $requester.Token @{ complaintId = $lifecycleComplaintId; employeeId = [int]$replacementEmployee }
Assert-Check ($reassigned.Status -eq 200) 'admin reassignment reaches both services'
[void](Wait-SqlValue $stateSql 'ASSIGNED:6:COMPLETED:ASSIGNED:6' 'reassignment lifecycle event')
$finalRows = Invoke-TestSql ('SELECT concat(count(*),chr(58),min(a."EmployeeId")) FROM "Assignments" a WHERE a."ComplaintId"=' + $lifecycleComplaintId)
$expectedFinalRows = '1:' + [int]$replacementEmployee
Assert-Check ($finalRows -eq $expectedFinalRows) 'lifecycle leaves exactly one assignment on the replacement employee'
$eventCount = Invoke-TestSql ('SELECT count(*) FROM outbox_events WHERE complaint_id=' + $lifecycleComplaintId + " AND status='COMPLETED'")
Assert-Check ($eventCount -eq '6') 'all six lifecycle and assignment events are durable and complete'
$heldState = Invoke-TestSql ('SELECT concat_ws(chr(58),c.status,c.aggregate_version::text,o.status) FROM complaints c JOIN outbox_events o ON o.complaint_id=c.id WHERE c.id=' + $complaint)
Assert-Check ($heldState -eq 'OPEN:1:DEAD') 'dead event remains quarantined during automatic reconciliation'

$dotnetComplaintId = [long](Get-Random -Minimum 100000000 -Maximum 999999999)
$dotnetEmployeeId = [int](Invoke-TestSql 'SELECT "Id" FROM "Employees" WHERE "Department"=''Technical Support'' AND "IsAvailable"=true ORDER BY "Id" LIMIT 1')
$gapCommand = @{ complaintId = $dotnetComplaintId; department = 'Technical Support'; lifecycleVersion = 2; idempotencyKey = [Guid]::NewGuid().ToString(); status = 'ASSIGNED' }
$initialGap = Invoke-DotNetApi POST '/api/assignments/auto' $gapCommand
Assert-Check ($initialGap.Status -eq 409) '.NET rejects a missing initial lifecycle version'
$initialCommand = @{ complaintId = $dotnetComplaintId; employeeId = $dotnetEmployeeId; lifecycleVersion = 1; idempotencyKey = [Guid]::NewGuid().ToString() }
$initialAssignment = Invoke-DotNetApi POST '/api/assignments' $initialCommand
$duplicateInitialAssignment = Invoke-DotNetApi POST '/api/assignments' $initialCommand
Assert-Check ($initialAssignment.Status -eq 200 -and $duplicateInitialAssignment.Status -eq 200) '.NET duplicate delivery replays one version-1 assignment'
$assignmentId = [int]$initialAssignment.Body.id
$employeeStatus = Invoke-DotNetApi PUT "/api/assignments/$assignmentId/status" @{
    status = 'IN_PROGRESS'; employeeId = $dotnetEmployeeId; complaintId = $dotnetComplaintId
    lifecycleVersion = 2; idempotencyKey = [Guid]::NewGuid().ToString()
}
$gapAfterInitial = Invoke-DotNetApi PUT "/api/assignments/$assignmentId/status" @{
    status = 'COMPLETED'; employeeId = $dotnetEmployeeId; complaintId = $dotnetComplaintId
    lifecycleVersion = 4; idempotencyKey = [Guid]::NewGuid().ToString()
}
$delayedStale = Invoke-DotNetApi POST '/api/assignments' $initialCommand
$dotnetFinal = Invoke-TestSql ('SELECT concat(a."Status",chr(58),a."LastAppliedLifecycleVersion",chr(58),(SELECT count(*) FROM "Assignments" b WHERE b."ComplaintId"=a."ComplaintId")) FROM "Assignments" a WHERE a."ComplaintId"=' + $dotnetComplaintId)
Assert-Check ($employeeStatus.Status -eq 200 -and $gapAfterInitial.Status -eq 409 -and $delayedStale.Status -eq 409 -and $dotnetFinal -eq 'IN_PROGRESS:2:1') '.NET atomic version checks reject gaps and delayed stale commands'

Write-Host "Phase 5 Compose integration checks: $script:passed passed, $script:failed failed."
if ($script:failed -ne 0) { exit 1 }
