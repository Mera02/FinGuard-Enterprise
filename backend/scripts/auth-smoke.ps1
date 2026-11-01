
$ErrorActionPreference = "Stop"
$base = "http://localhost:8080/api/v1"

function Assert-Http {
    param(
        [string]$Name,
        [int]$Expected,
        [scriptblock]$Action
    )

    try {
        $response = & $Action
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

# Anonymous session and CSRF
$csrf = Invoke-RestMethod `
    "$base/auth/csrf" `
    -SessionVariable webSession

Assert-Http "CSRF protection" 403 {
    Invoke-WebRequest `
        "$base/auth/login" `
        -Method Post `
        -WebSession $webSession `
        -UseBasicParsing `
        -ContentType "application/json" `
        -Body '{"loginIdentifier":"unknown","password":"wrong"}'
}

Assert-Http "Invalid credentials" 401 {
    Invoke-WebRequest `
        "$base/auth/login" `
        -Method Post `
        -WebSession $webSession `
        -UseBasicParsing `
        -Headers @{"X-CSRF-TOKEN" = $csrf.token} `
        -ContentType "application/json" `
        -Body '{"loginIdentifier":"unknown","password":"wrong"}'
}

# Successful login
$secure = Read-Host "Dev analyst password" -AsSecureString
$password = (
    [pscredential]::new("dev", $secure)
).GetNetworkCredential().Password

$body = @{
    loginIdentifier = "dev.analyst"
    password = $password
} | ConvertTo-Json

Remove-Variable password, secure

$login = Invoke-RestMethod `
    "$base/auth/login" `
    -Method Post `
    -WebSession $webSession `
    -Headers @{"X-CSRF-TOKEN" = $csrf.token} `
    -ContentType "application/json" `
    -Body $body

Remove-Variable body

$me = Invoke-RestMethod `
    "$base/auth/me" `
    -WebSession $webSession

if (
    $login.userId -ne $me.userId -or
    $me.role -ne "FRAUD_ANALYST"
) {
    throw "Authenticated session verification failed"
}

Write-Host "PASS: Login and authenticated session"

# Logout with refreshed CSRF
$csrf2 = Invoke-RestMethod `
    "$base/auth/csrf" `
    -WebSession $webSession

$logout = Invoke-WebRequest `
    "$base/auth/logout" `
    -Method Post `
    -WebSession $webSession `
    -UseBasicParsing `
    -Headers @{"X-CSRF-TOKEN" = $csrf2.token}

if ($logout.StatusCode -ne 204) {
    throw "Logout failed"
}

Write-Host "PASS: Logout (HTTP 204)"

Assert-Http "Old session rejected" 401 {
    Invoke-WebRequest `
        "$base/auth/me" `
        -WebSession $webSession `
        -UseBasicParsing
}

# Logout without authentication
$anonymousCsrf = Invoke-RestMethod `
    "$base/auth/csrf" `
    -SessionVariable anonymousSession

Assert-Http "Anonymous logout rejected" 401 {
    Invoke-WebRequest `
        "$base/auth/logout" `
        -Method Post `
        -WebSession $anonymousSession `
        -UseBasicParsing `
        -Headers @{"X-CSRF-TOKEN" = $anonymousCsrf.token}
}

Write-Host "ALL AUTH SMOKE TESTS PASSED"
