
$ErrorActionPreference = "Stop"

$base = "http://localhost:8080/api/v1"

function Assert-Status {
    param(
        [string]$Name,
        [string]$Url,
        $Session,
        [int]$Expected
    )

    $params = @{
        Uri = $Url
        UseBasicParsing = $true
        ErrorAction = "Stop"
    }

    if ($null -ne $Session) {
        $params.WebSession = $Session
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
        throw "$Name failed: expected $Expected, got $actual"
    }

    Write-Host "PASS: $Name (HTTP $actual)"
}

function Login-As {
    param(
        [string]$Username,
        [string]$ExpectedRole,
        [string]$Password
    )

    $session = New-Object `
        Microsoft.PowerShell.Commands.WebRequestSession

    $csrf = Invoke-RestMethod `
        -Uri "$base/auth/csrf" `
        -WebSession $session

    $body = @{
        loginIdentifier = $Username
        password = $Password
    } | ConvertTo-Json

    $login = Invoke-RestMethod `
        -Uri "$base/auth/login" `
        -Method Post `
        -WebSession $session `
        -Headers @{"X-CSRF-TOKEN" = $csrf.token} `
        -ContentType "application/json" `
        -Body $body

    if ($login.role -ne $ExpectedRole) {
        throw "Unexpected role for $Username"
    }

    Write-Host "PASS: $ExpectedRole login"

    return $session
}

# Normalize JSON array responses into individual records.
# This avoids nested arrays in Windows PowerShell 5.1.
function Get-Records {
    param(
        [string]$Url,
        $Session
    )

    $response = Invoke-RestMethod `
        -Uri $Url `
        -WebSession $Session

    foreach ($record in $response) {
        if ($null -ne $record) {
            Write-Output $record
        }
    }
}

Write-Host "=== FINGUARD TRANSACTION SEARCH TEST ==="

# 1. Anonymous access
Assert-Status `
    -Name "Anonymous search blocked" `
    -Url "$base/transactions/search" `
    -Session $null `
    -Expected 401

# 2. Development password
$secure = Read-Host `
    "Shared dev test password" -AsSecureString

$password = (
    [pscredential]::new("dev", $secure)
).GetNetworkCredential().Password

# 3. Fraud Analyst login
$analyst = Login-As `
    -Username "dev.analyst" `
    -ExpectedRole "FRAUD_ANALYST" `
    -Password $password

# 4. Read reference transactions
$all = @(
    Get-Records `
        -Url "$base/transactions" `
        -Session $analyst
)

if ($all.Count -eq 0) {
    throw "No reference transactions found"
}

# IMPORTANT: Select exactly one transaction.
$target = $all[0]

if (
    -not $target.id -or
    -not $target.sourceAccountIdentifier
) {
    throw "Invalid reference transaction"
}

Write-Host "Reference transaction: $($target.id)"

# 5. Search by account
$account = [uri]::EscapeDataString(
    [string]$target.sourceAccountIdentifier
)

$accountMatches = @(
    Get-Records `
        -Url "$base/transactions/search?account=$account" `
        -Session $analyst
)

$found = @(
    $accountMatches | Where-Object {
        $_.id -eq $target.id
    }
)

if ($found.Count -lt 1) {
    throw "Account search did not return reference transaction"
}

Write-Host "PASS: Account search"

# 6. Currency filtering
$currency = [string]$target.currencyCode

$currencyMatches = @(
    Get-Records `
        -Url "$base/transactions/search?currency=$currency" `
        -Session $analyst
)

$incorrectCurrency = @(
    $currencyMatches | Where-Object {
        $_.currencyCode -ne $currency
    }
)

if (
    $currencyMatches.Count -eq 0 -or
    $incorrectCurrency.Count -gt 0
) {
    throw "Currency filter returned incorrect records"
}

Write-Host "PASS: Currency filtering"

# 7. Combined filtering
$amount = [uri]::EscapeDataString(
    [string]$target.amount
)

$url = "$base/transactions/search?account=$account" +
       "&currency=$currency" +
       "&minAmount=$amount" +
       "&maxAmount=$amount"

$combined = @(
    Get-Records `
        -Url $url `
        -Session $analyst
)

$combinedMatches = @(
    $combined | Where-Object {
        $_.id -eq $target.id
    }
)

if ($combinedMatches.Count -lt 1) {
    throw "Combined filter did not return reference transaction"
}

Write-Host "PASS: Combined search and filtering"

# 8. Empty search
$empty = @(
    Get-Records `
        -Url "$base/transactions/search?account=NO-MATCH-999999" `
        -Session $analyst
)

if ($empty.Count -ne 0) {
    throw "Expected an empty search result"
}

Write-Host "PASS: Empty search result"

# 9. Invalid criteria
Assert-Status `
    -Name "Invalid currency rejected" `
    -Url "$base/transactions/search?currency=GBP" `
    -Session $analyst `
    -Expected 400

Assert-Status `
    -Name "Invalid amount range rejected" `
    -Url "$base/transactions/search?minAmount=500&maxAmount=100" `
    -Session $analyst `
    -Expected 400

Assert-Status `
    -Name "Invalid account rejected" `
    -Url "$base/transactions/search?account=ACC_%25" `
    -Session $analyst `
    -Expected 400

# 10. Administrator authorization
$admin = Login-As `
    -Username "dev.admin" `
    -ExpectedRole "ADMINISTRATOR" `
    -Password $password

Assert-Status `
    -Name "Administrator search blocked" `
    -Url "$base/transactions/search" `
    -Session $admin `
    -Expected 403

# 11. Supervisor authorization
$supervisor = Login-As `
    -Username "dev.supervisor" `
    -ExpectedRole "SUPERVISOR" `
    -Password $password

Assert-Status `
    -Name "Supervisor search blocked" `
    -Url "$base/transactions/search" `
    -Session $supervisor `
    -Expected 403

Remove-Variable password,secure `
    -ErrorAction SilentlyContinue

Write-Host ""
Write-Host "ALL TRANSACTION SEARCH SMOKE TESTS PASSED"
