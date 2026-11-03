
# TASK-055 - FinGuard Enterprise Full Regression
# Compatible with Windows PowerShell 5.1
# No Git push or database reset.
# Raw logs are saved outside the Git repository.

$ErrorActionPreference = "Continue"

$root = Split-Path -Parent $PSScriptRoot

$backend = Join-Path $root "backend"
$frontend = Join-Path $root "frontend"

$reportDir = Join-Path $root "docs\qa"

$summaryPath = Join-Path $reportDir `
    "TASK-055_AUTOMATED_RESULTS.md"

$reportPath = Join-Path $reportDir `
    "TASK-055_REGRESSION_REPORT.md"

$runId = Get-Date -Format "yyyyMMdd_HHmmss"

$logDir = Join-Path $env:TEMP `
    ("FinGuard_TASK055_" + $runId)

New-Item -ItemType Directory -Force `
    -Path $reportDir | Out-Null

New-Item -ItemType Directory -Force `
    -Path $logDir | Out-Null

$backendLog = Join-Path $logDir "backend-tests.log"
$buildLog = Join-Path $logDir "frontend-build.log"
$lintLog = Join-Path $logDir "frontend-lint.log"

Write-Host ""
Write-Host "======================================"
Write-Host " FINGUARD - TASK-055 REGRESSION"
Write-Host "======================================"
Write-Host ""

# ------------------------------------
# 1. Backend regression
# ------------------------------------

Write-Host "[1/3] Backend Maven regression..."

Push-Location $backend

try {
    & .\mvnw.cmd clean test *> $backendLog
    $backendExit = $LASTEXITCODE
}
finally {
    Pop-Location
}

# Read current Maven Surefire results.

$tests = 0
$failures = 0
$errors = 0
$skipped = 0
$suites = 0

$surefireDir = Join-Path $backend `
    "target\surefire-reports"

$xmlFiles = @(
    Get-ChildItem `
        -Path $surefireDir `
        -Filter "TEST-*.xml" `
        -File `
        -ErrorAction SilentlyContinue
)

foreach ($file in $xmlFiles) {

    try {
        [xml]$xml = Get-Content `
            -Path $file.FullName -Raw

        $suite = $xml.testsuite

        if ($null -ne $suite) {
            $suites++
            $tests += [int]$suite.tests
            $failures += [int]$suite.failures
            $errors += [int]$suite.errors
            $skipped += [int]$suite.skipped
        }
    }
    catch {
        Write-Warning "Cannot read a test report."
    }
}

$backendPassed = (
    ($backendExit -eq 0) -and
    ($tests -gt 0) -and
    ($failures -eq 0) -and
    ($errors -eq 0) -and
    ($skipped -eq 0)
)

# ------------------------------------
# 2. Frontend production build
# ------------------------------------

Write-Host "[2/3] Frontend production build..."

Push-Location $frontend

try {
    & npm.cmd run build *> $buildLog
    $buildExit = $LASTEXITCODE

    # --------------------------------
    # 3. Frontend lint
    # --------------------------------

    Write-Host "[3/3] Frontend lint..."

    & npm.cmd run lint *> $lintLog
    $lintExit = $LASTEXITCODE
}
finally {
    Pop-Location
}

$buildPassed = ($buildExit -eq 0)
$lintPassed = ($lintExit -eq 0)

if ($backendPassed) {
    $backendStatus = "PASS"
}
else {
    $backendStatus = "FAIL"
}

if ($buildPassed) {
    $buildStatus = "PASS"
}
else {
    $buildStatus = "FAIL"
}

if ($lintPassed) {
    $lintStatus = "PASS"
}
else {
    $lintStatus = "FAIL"
}

# ------------------------------------
# 4. Save automated results
# ------------------------------------

$date = Get-Date -Format "yyyy-MM-dd HH:mm:ss"

$summary = @(
    "# TASK-055 - Automated Regression Results",
    "",
    "Project: FinGuard Enterprise",
    "Execution date: $date",
    "Environment: Local development",
    "",
    "## Automated Checks",
    "",
    "| Check | Result |",
    "|---|---|",
    "| Backend Maven tests | $backendStatus |",
    "| Frontend build | $buildStatus |",
    "| Frontend lint | $lintStatus |",
    "",
    "## JUnit Summary",
    "",
    "| Metric | Count |",
    "|---|---:|",
    "| Test suites | $suites |",
    "| Executed tests | $tests |",
    "| Failures | $failures |",
    "| Errors | $errors |",
    "| Skipped | $skipped |",
    "",
    "## Evidence",
    "",
    "Raw test logs were saved outside the Git repository.",
    "Log folder: $logDir",
    "",
    "JUnit test counts are not equivalent to",
    "the approved TC-001 to TC-098 catalogue.",
    "",
    "Test catalogue reconciliation is still required."
)

$summary | Set-Content `
    -Path $summaryPath `
    -Encoding UTF8

# ------------------------------------
# 5. Create catalogue report
# ------------------------------------

# Do not overwrite manual reconciliation
# if this script is executed again.

if (-not (Test-Path $reportPath)) {

    $report = @(
        "# TASK-055 - Regression Report",
        "",
        "Project: FinGuard Enterprise",
        "Milestone: M11",
        "Execution date: $date",
        "",
        "## Test Catalogue",
        "",
        "Status: PASS, FAIL, BLOCKED,",
        "NOT APPLICABLE or PENDING.",
        "",
        "| Test Case | Status | Evidence / Notes |",
        "|---|---|---|"
    )

    for ($i = 1; $i -le 98; $i++) {

        $caseId = "TC-{0:D3}" -f $i

        $report += (
            "| " + $caseId +
            " | PENDING | Not reconciled yet |"
        )
    }

    $report += @(
        "",
        "## Manual Integration Checks",
        "",
        "| Scenario | Status | Notes |",
        "|---|---|---|",
        "| Authentication and logout | PENDING | |",
        "| Transaction management | PENDING | |",
        "| Fraud evaluation results | PENDING | |",
        "| Fraud alert management | PENDING | |",
        "| Investigation management | PENDING | |",
        "| Monitoring dashboard | PENDING | |",
        "| User administration | PENDING | |",
        "| Audit history | PENDING | |",
        "| Cross-role authorization | PENDING | |",
        "| CSRF and session handling | PENDING | |",
        "",
        "## Release Blockers",
        "",
        "| ID | Severity | Description | Status |",
        "|---|---|---|---|",
        "| - | - | Review required | PENDING |",
        "",
        "## Final Status",
        "",
        "PENDING REVIEW",
        "",
        "Completion requires applicable TC-001",
        "to TC-098 outcomes to be reconciled.",
        "",
        "Do not mark this task completed",
        "based only on the Maven test count."
    )

    $report | Set-Content `
        -Path $reportPath `
        -Encoding UTF8
}

# ------------------------------------
# 6. Console results
# ------------------------------------

Write-Host ""
Write-Host "======================================"
Write-Host " TASK-055 AUTOMATED RESULTS"
Write-Host "======================================"

Write-Host "Backend: $backendStatus"
Write-Host "JUnit tests: $tests"
Write-Host "Failures: $failures"
Write-Host "Errors: $errors"
Write-Host "Skipped: $skipped"

Write-Host ""
Write-Host "Frontend build: $buildStatus"
Write-Host "Frontend lint: $lintStatus"

Write-Host ""
Write-Host "Automated report:"
Write-Host $summaryPath

Write-Host ""
Write-Host "Catalogue report:"
Write-Host $reportPath

Write-Host ""
Write-Host "Raw logs:"
Write-Host $logDir

Write-Host ""

if (
    $backendPassed -and
    $buildPassed -and
    $lintPassed
) {
    Write-Host "AUTOMATED CHECKS PASSED"
    Write-Host "Catalogue review still required."
}
else {
    Write-Host "AUTOMATED CHECKS FAILED"
    Write-Host "Check the log files."

    if (-not $backendPassed) {
        Write-Host ""
        Write-Host "Last backend log lines:"

        Get-Content $backendLog -Tail 30
    }

    if (-not $buildPassed) {
        Write-Host ""
        Write-Host "Last frontend build log lines:"

        Get-Content $buildLog -Tail 20
    }

    if (-not $lintPassed) {
        Write-Host ""
        Write-Host "Last frontend lint log lines:"

        Get-Content $lintLog -Tail 20
    }

    exit 1
}
