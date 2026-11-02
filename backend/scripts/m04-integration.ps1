
$ErrorActionPreference = "Stop"
$base = "http://localhost:8080/api/v1"

function Invoke-Api {
    param(
        [string]$Path,
        [string]$Method = "GET",
        $Session,
        [string]$Token,
        $JsonBody
    )

    $params = @{
        Uri = "$base$Path"
        Method = $Method
        UseBasicParsing = $true
        ErrorAction = "Stop"
    }

    if ($null -ne $Session) {
        $params.WebSession = $Session
    }

    if ($Token) {
        $params.Headers = @{
            "X-CSRF-TOKEN" = $Token
        }
    }

    if ($PSBoundParameters.ContainsKey("JsonBody")) {
        $params.ContentType = "application/json"
        $params.Body = ConvertTo-Json `
            -InputObject $JsonBody -Depth 6 -Compress
    }

    try {
        $response = Invoke-WebRequest @params

        $data = $null
        if ($response.Content) {
            $data = ConvertFrom-Json `
                -InputObject $response.Content
        }

        return [pscustomobject]@{
            Status = [int]$response.StatusCode
            Data = $data
        }
    }
    catch {
        if ($null -eq $_.Exception.Response) {
            throw
        }

        return [pscustomobject]@{
            Status = [int]$_.Exception.Response.StatusCode
            Data = $null
        }
    }
}

function Assert-Status {
    param(
        [string]$Name,
        [int]$Actual,
        [int]$Expected
    )

    if ($Actual -ne $Expected) {
        throw "FAIL: $Name - expected $Expected, got $Actual"
    }

    Write-Host "PASS: $Name (HTTP $Actual)"
}

Write-Host "=== FINGUARD M04 INTEGRATION TEST ==="

# 1. Public health endpoint
$health = Invoke-Api -Path "/health"
Assert-Status "Backend health" $health.Status 200

# 2. Anonymous access must be rejected
$anonymous = Invoke-Api -Path "/transactions"
Assert-Status "Anonymous access rejected" $anonymous.Status 401

# 3. Read dev password securely
$secure = Read-Host "Shared dev test password" -AsSecureString

$password = (
    [pscredential]::new("dev", $secure)
).GetNetworkCredential().Password

# 4. Authenticate as Fraud Analyst
$csrf = Invoke-RestMethod `
    -Uri "$base/auth/csrf" `
    -SessionVariable analystSession

$analyst = Invoke-Api `
    -Path "/auth/login" `
    -Method "POST" `
    -Session $analystSession `
    -Token $csrf.token `
    -JsonBody @{
        loginIdentifier = "dev.analyst"
        password = $password
    }

Assert-Status "Analyst login" $analyst.Status 200

if ($analyst.Data.role -ne "FRAUD_ANALYST") {
    throw "Incorrect analyst role"
}

$csrf = Invoke-RestMethod `
    -Uri "$base/auth/csrf" `
    -WebSession $analystSession

# 5. Create a unique synthetic transaction
$source = "SYNTH-M04-" + (
    [guid]::NewGuid().ToString("N")
).Substring(0, 8).ToUpperInvariant()

$body = @{
    sourceAccountIdentifier = $source
    destinationAccountIdentifier = "SYNTH-M04-DEST"
    amount = "2500.75"
    currencyCode = "BAM"
    transactionTimestamp = (
        Get-Date
    ).ToUniversalTime().ToString("o")
}

$created = Invoke-Api `
    -Path "/transactions" `
    -Method "POST" `
    -Session $analystSession `
    -Token $csrf.token `
    -JsonBody $body

Assert-Status "Transaction created" $created.Status 201

$id = $created.Data.id

if (-not $id) {
    throw "Created transaction has no UUID"
}

Write-Host "CREATED TRANSACTION ID: $id"

# 6. Read the exact transaction from PostgreSQL API
$details = Invoke-Api `
    -Path "/transactions/$id" `
    -Session $analystSession

Assert-Status "Transaction details" $details.Status 200

if (
    $details.Data.id -ne $id -or
    $details.Data.sourceAccountIdentifier -ne $source -or
    $details.Data.currencyCode -ne "BAM" -or
    [decimal]::Parse(
        $details.Data.amount,
        [cultureinfo]::InvariantCulture
    ) -ne [decimal]2500.75
) {
    throw "Persisted transaction data mismatch"
}

Write-Host "PASS: Persisted transaction data matches"

# 7. Verify transaction appears in the list
$list = Invoke-Api `
    -Path "/transactions" `
    -Session $analystSession

Assert-Status "Transaction list" $list.Status 200

$before = @($list.Data)

if (@($before | Where-Object { $_.id -eq $id }).Count -ne 1) {
    throw "Created transaction missing from list"
}

Write-Host "PASS: Created transaction is listed"

# 8. Invalid input must be rejected
if ($before.Count -ge 100) {
    throw "List reached 100 records; DB count verification required"
}

$invalidBody = $body.Clone()
$invalidBody.currencyCode = "GBP"

$invalid = Invoke-Api `
    -Path "/transactions" `
    -Method "POST" `
    -Session $analystSession `
    -Token $csrf.token `
    -JsonBody $invalidBody

Assert-Status "Invalid currency rejected" $invalid.Status 400

$after = Invoke-Api `
    -Path "/transactions" `
    -Session $analystSession

Assert-Status "List after invalid request" $after.Status 200

if (@($after.Data).Count -ne $before.Count) {
    throw "Unexpected transaction count change"
}

Write-Host "PASS: Invalid request created no transaction"

# 9. Missing transaction must return 404
$missing = Invoke-Api `
    -Path "/transactions/00000000-0000-4000-8000-000000000001" `
    -Session $analystSession

Assert-Status "Missing transaction" $missing.Status 404

# 10. Supervisor must not create transactions
$csrfSupervisor = Invoke-RestMethod `
    -Uri "$base/auth/csrf" `
    -SessionVariable supervisorSession

$supervisor = Invoke-Api `
    -Path "/auth/login" `
    -Method "POST" `
    -Session $supervisorSession `
    -Token $csrfSupervisor.token `
    -JsonBody @{
        loginIdentifier = "dev.supervisor"
        password = $password
    }

Assert-Status "Supervisor login" $supervisor.Status 200

$csrfSupervisor = Invoke-RestMethod `
    -Uri "$base/auth/csrf" `
    -WebSession $supervisorSession

$forbidden = Invoke-Api `
    -Path "/transactions" `
    -Method "POST" `
    -Session $supervisorSession `
    -Token $csrfSupervisor.token `
    -JsonBody $body

Assert-Status "Supervisor creation blocked" $forbidden.Status 403

Remove-Variable password, secure -ErrorAction SilentlyContinue

# 11. Logout and expired session
$logout = Invoke-Api `
    -Path "/auth/logout" `
    -Method "POST" `
    -Session $analystSession `
    -Token $csrf.token

Assert-Status "Analyst logout" $logout.Status 204

$afterLogout = Invoke-Api `
    -Path "/transactions" `
    -Session $analystSession

Assert-Status "Logged-out session rejected" $afterLogout.Status 401

Write-Host ""
Write-Host "ALL M04 INTEGRATION TESTS PASSED"
