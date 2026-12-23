<#
.SYNOPSIS
Starts the app on a throwaway database, runs the smoke scenario of a TZ step, prints the table.

.DESCRIPTION
The app is started with `mvnw spring-boot:test-run` from TestShopApplication (src/test):
Postgres comes from Testcontainers and is removed when the app stops, so every run starts
from an empty database and the dev database is not touched. Nothing of this is in the jar.

The admin is created by AdminInitializer from APP_ADMIN_EMAIL / APP_ADMIN_PASSWORD, set only
for the started process; the password is random for each run and is not saved anywhere.

At the end the script stops only the process tree it started. Docker Desktop must be running.

.EXAMPLE
.\scripts\smoke\run.ps1 -Step 2.3
.\scripts\smoke\run.ps1 -Step all
#>
param(
    [Parameter(Mandatory)][string]$Step,
    [int]$Port = 18080,
    [int]$StartupTimeoutSeconds = 240
)

$ErrorActionPreference = 'Stop'
[Console]::OutputEncoding = New-Object System.Text.UTF8Encoding $false

$repo = Split-Path -Parent (Split-Path -Parent $PSScriptRoot)
$backend = Join-Path $repo 'backend'
$script:WorkDir = Join-Path $backend 'target\smoke'
$script:BaseUrl = "http://localhost:$Port"
New-Item -ItemType Directory -Force $script:WorkDir | Out-Null

. (Join-Path $PSScriptRoot 'lib.ps1')

$stepsDir = Join-Path $PSScriptRoot 'steps'
$scenarios = if ($Step -eq 'all') {
    Get-ChildItem $stepsDir -Filter '*.ps1' |
        Sort-Object { [version]$_.BaseName } | ForEach-Object { $_.FullName }
} else {
    $file = Join-Path $stepsDir "$Step.ps1"
    if (-not (Test-Path $file)) { throw "No scenario for step $Step ($file)" }
    @($file)
}

$listening = Get-NetTCPConnection -LocalPort $Port -State Listen -ErrorAction SilentlyContinue
if ($listening) { throw "Port $Port is already in use: pass -Port" }

$adminEmail = 'smoke-admin@local.test'
$adminPassword = [guid]::NewGuid().ToString('N')
$log = Join-Path $script:WorkDir 'app.log'
$errLog = Join-Path $script:WorkDir 'app-err.log'

# set for the started process only, restored in finally
$envNames = 'JAVA_HOME', 'SERVER_PORT', 'APP_ADMIN_EMAIL', 'APP_ADMIN_PASSWORD'
$savedEnv = @{}
foreach ($name in $envNames) {
    $savedEnv[$name] = [Environment]::GetEnvironmentVariable($name, 'Process')
}
$process = $null
$exitCode = 1
try {
    $env:JAVA_HOME = Join-Path $HOME '.jdks\temurin-21.0.13'
    $env:SERVER_PORT = [string]$Port
    $env:APP_ADMIN_EMAIL = $adminEmail
    $env:APP_ADMIN_PASSWORD = $adminPassword

    Write-Host "Starting the app on port $Port (log: $log) ..."
    $process = Start-Process -FilePath (Join-Path $backend 'mvnw.cmd') -WorkingDirectory $backend `
        -ArgumentList @('--batch-mode', 'spring-boot:test-run',
            '-Dspring-boot.test-run.main-class=io.github.olgastarikova.ateliershop.TestShopApplication') `
        -RedirectStandardOutput $log -RedirectStandardError $errLog -NoNewWindow -PassThru
    foreach ($name in $envNames) {
        [Environment]::SetEnvironmentVariable($name, $savedEnv[$name], 'Process')
    }

    $deadline = (Get-Date).AddSeconds($StartupTimeoutSeconds)
    while ($true) {
        $health = & curl.exe -s -o NUL -w '%{http_code}' "$($script:BaseUrl)/actuator/health"
        if ($health -eq '200') { break }
        if ($process.HasExited) {
            Get-Content $log -Tail 40 | Write-Host
            throw "The app exited during startup, see $log"
        }
        if ((Get-Date) -gt $deadline) {
            throw "The app did not start in $StartupTimeoutSeconds s, see $log"
        }
        Start-Sleep -Seconds 2
    }
    Write-Host 'The app is up.'

    # tokens shared by all scenarios
    $login = Invoke-Api -Method POST -Path '/auth/login' `
        -Body @{ email = $adminEmail; password = $adminPassword }
    if ($login.Status -ne 200) { throw "Admin login failed: $($login.Status) $($login.Text)" }
    $script:AdminToken = $login.Json.token

    $userEmail = 'smoke-user@local.test'
    $userPassword = [guid]::NewGuid().ToString('N')
    $registered = Invoke-Api -Method POST -Path '/auth/register' -Body @{
        email = $userEmail; password = $userPassword; repeatPassword = $userPassword
        firstName = 'Smoke'; lastName = 'User'
    }
    if ($registered.Status -ne 201) {
        throw "User registration failed: $($registered.Status) $($registered.Text)"
    }
    $login = Invoke-Api -Method POST -Path '/auth/login' `
        -Body @{ email = $userEmail; password = $userPassword }
    if ($login.Status -ne 200) { throw "User login failed: $($login.Status) $($login.Text)" }
    $script:UserToken = $login.Json.token

    $reports = @()
    foreach ($scenario in $scenarios) {
        $script:Results.Clear()
        . $scenario
        $name = [IO.Path]::GetFileNameWithoutExtension($scenario)
        $report = Format-Report -Title "Step $name"
        [IO.File]::WriteAllText((Join-Path $script:WorkDir "report-$name.md"), $report, $script:Utf8)
        $reports += $report
        $failedHere = @($script:Results | Where-Object { -not $_.Passed }).Count
        if ($failedHere -gt 0) { $script:AnyFailed = $true }
    }
    Write-Host ''
    Write-Host ($reports -join ([Environment]::NewLine * 2))
    $exitCode = if ($script:AnyFailed) { 1 } else { 0 }
} finally {
    foreach ($name in $envNames) {
        [Environment]::SetEnvironmentVariable($name, $savedEnv[$name], 'Process')
    }
    if ($process -and -not $process.HasExited) {
        Write-Host "Stopping the app (process tree $($process.Id)) ..."
        # mvnw.cmd starts java as a child: stop the whole tree we started, nothing else
        & taskkill.exe /PID $process.Id /T /F | Out-Null
    }
}
exit $exitCode
