
$ErrorActionPreference = "Stop"
$base = "http://localhost:8080/api/v1"

$accounts = @(
    @{ User = "dev.admin"; Role = "ADMINISTRATOR" },
    @{ User = "dev.analyst"; Role = "FRAUD_ANALYST" },
    @{ User = "dev.supervisor"; Role = "SUPERVISOR" }
)

$checks = @(
    @{
        Name = "Transaction listing"
        Method = "GET"
        Path = "/transactions"
        Allow = @("FRAUD_ANALYST")
    },
    
    @{
        Name = "Missing transaction details"
        Method = "GET"
        Path = "/transactions/00000000-0000-4000-8000-000000000001"
        Allow = @("FRAUD_ANALYST")
    },

    
    @{
        Name = "Dataset population"
        Method = "POST"
        Path = "/datasets/populate"
        Allow = @("ADMINISTRATOR")
    },


    @{
        Name = "Transaction creation"
        Method = "POST"
        Path = "/transactions"
        Allow = @("ADMINISTRATOR", "FRAUD_ANALYST")
    },
    @{
        Name = "Audit history"
        Method = "GET"
        Path = "/audit/history"
        Allow = @("ADMINISTRATOR")
    },
    @{
        Name = "Investigation decision history"
        Method = "GET"
        Path = "/investigations/00000000-0000-4000-8000-000000000001/history"
        Allow = @("SUPERVISOR")
    },
    @{
        Name = "Fraud alerts"
        Method = "GET"
        Path = "/alerts"
        Allow = @("FRAUD_ANALYST", "SUPERVISOR")
    },
    @{
        Name = "Monitoring dashboard"
        Method = "GET"
        Path = "/monitoring/dashboard"
        Allow = @("FRAUD_ANALYST", "SUPERVISOR")
    },
    @{
        Name = "Unknown operation"
        Method = "GET"
        Path = "/unknown-operation"
        Allow = @()
    }
)

function Assert-Status {
    param(
        [string]$Name,
        [string]$Method,
        [string]$Path,
        [int]$Expected,
        $Session,
        [string]$CsrfToken
    )

    $params = @{
        Uri = "$base$Path"
        Method = $Method
        WebSession = $Session
        UseBasicParsing = $true
        ErrorAction = "Stop"
    }

    if ($Method -ne "GET") {
        $params.Headers = @{
            "X-CSRF-TOKEN" = $CsrfToken
        }
        $params.ContentType = "application/json"
        $params.Body = "{}"
    }

    try {
        $response = Invoke-WebRequest @params
        $actual = [int]$response.StatusCode
    }
    catch {
        if ($null -eq $_.Exception.Response) {
            throw
        }

        $actual = [int]$_.Exception.Response.StatusCode
    }

    if ($actual -ne $Expected) {
        throw "FAIL: $Name - expected $Expected, got $actual"
    }

    Write-Host "PASS: $Name (HTTP $actual)"
}

$secure = Read-Host "Shared dev test password" -AsSecureString

$password = (
    [pscredential]::new("dev", $secure)
).GetNetworkCredential().Password

foreach ($account in $accounts) {

    Write-Host ""
    Write-Host "TESTING ROLE: $($account.Role)"

    $csrf = Invoke-RestMethod `
        "$base/auth/csrf" `
        -SessionVariable webSession

    $body = @{
        loginIdentifier = $account.User
        password = $password
    } | ConvertTo-Json

    $login = Invoke-RestMethod `
        "$base/auth/login" `
        -Method Post `
        -WebSession $webSession `
        -Headers @{"X-CSRF-TOKEN" = $csrf.token} `
        -ContentType "application/json" `
        -Body $body

    if ($login.role -ne $account.Role) {
        throw "Incorrect authenticated role"
    }

    Write-Host "PASS: Authentication"

    # Login rotates CSRF state.
    $csrf = Invoke-RestMethod `
        "$base/auth/csrf" `
        -WebSession $webSession

    foreach ($check in $checks) {

        $allowed = $check.Allow -contains $account.Role

        # Allowed route: 404 because controller not built yet.
        # Denied route: 403 from Spring Security.
        
        $expected = if (-not $allowed) {
            403
        }
        elseif (
            $check.Path -eq "/transactions" -and
            $check.Method -eq "GET"
        ) {
            200
        }
        elseif (
            $check.Path -eq "/transactions" -and
            $check.Method -eq "POST"
        ) {
            400
        }
        
        elseif (
            $check.Path -eq "/datasets/populate" -and
            $check.Method -eq "POST"
        ) {
            400
        }

        else {
            404
        }


        Assert-Status `
            -Name $check.Name `
            -Method $check.Method `
            -Path $check.Path `
            -Expected $expected `
            -Session $webSession `
            -CsrfToken $csrf.token
    }

    # End the current test session.
    $logout = Invoke-WebRequest `
        "$base/auth/logout" `
        -Method Post `
        -WebSession $webSession `
        -UseBasicParsing `
        -Headers @{"X-CSRF-TOKEN" = $csrf.token}

    if ($logout.StatusCode -ne 204) {
        throw "Logout failed"
    }

    Write-Host "PASS: Logout"
}

Remove-Variable password, secure, body -ErrorAction SilentlyContinue

Write-Host ""
Write-Host "ALL ROLE AUTHORIZATION SMOKE TESTS PASSED"
