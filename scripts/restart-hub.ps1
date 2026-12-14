<#
.SYNOPSIS
    Cleanly stops any existing Stream Hub / watchdog processes on port 5000 and starts HubOnly in this window.
.PARAMETER DryRun
    List processes that would be stopped without stopping them or launching Hub.
#>
[CmdletBinding()]
param(
    [switch]$DryRun
)

$ErrorActionPreference = 'Stop'
$RepoRoot = (Resolve-Path -LiteralPath (Join-Path $PSScriptRoot '..')).Path
$SelfPid  = $PID

Write-Host '================================================' -ForegroundColor Cyan
Write-Host '  Restarting SPD Stream Hub 2.0...' -ForegroundColor Cyan
Write-Host '================================================' -ForegroundColor Cyan

# 1. Stop any existing launch-stream.ps1 watchdog (excluding ourselves)
$watchdogs = Get-CimInstance Win32_Process | Where-Object {
    $_.ProcessId -ne $SelfPid -and
    ($_.Name -eq 'powershell.exe' -or $_.Name -eq 'pwsh.exe') -and
    $_.CommandLine -like '*launch-stream.ps1*'
}
foreach ($w in $watchdogs) {
    if ($DryRun) {
        Write-Host "[DryRun] Would stop watchdog PID $($w.ProcessId)" -ForegroundColor Yellow
    } else {
        Write-Host "[Stop] Watchdog PID $($w.ProcessId)" -ForegroundColor Yellow
        Stop-Process -Id $w.ProcessId -Force -ErrorAction SilentlyContinue
    }
}

# 2. Stop any process listening on port 5000
$listeners = Get-NetTCPConnection -LocalPort 5000 -State Listen -ErrorAction SilentlyContinue |
    Select-Object -ExpandProperty OwningProcess -Unique
foreach ($procId in $listeners) {
    if ($DryRun) {
        Write-Host "[DryRun] Would stop port 5000 listener PID $procId" -ForegroundColor Yellow
    } else {
        Write-Host "[Stop] Port 5000 listener PID $procId" -ForegroundColor Yellow
        Stop-Process -Id $procId -Force -ErrorAction SilentlyContinue
    }
}

# 3. Stop any stray Hub uvicorn python processes
$uvicorns = Get-CimInstance Win32_Process | Where-Object {
    $_.Name -eq 'python.exe' -and $_.CommandLine -like '*hub.app.main:app*'
}
foreach ($u in $uvicorns) {
    if ($DryRun) {
        Write-Host "[DryRun] Would stop Hub Python PID $($u.ProcessId)" -ForegroundColor Yellow
    } else {
        Write-Host "[Stop] Hub Python PID $($u.ProcessId)" -ForegroundColor Yellow
        Stop-Process -Id $u.ProcessId -Force -ErrorAction SilentlyContinue
    }
}

if ($DryRun) {
    Write-Host '[DryRun] Complete. No processes were stopped or started.' -ForegroundColor Green
    exit 0
}

Start-Sleep -Seconds 1
Write-Host ''
Write-Host '[Start] Launching Stream Hub 2.0 (HubOnly + watchdog)...' -ForegroundColor Green
Write-Host 'Press Ctrl+C in this window anytime to stop Stream Hub cleanly.' -ForegroundColor DarkGray
Write-Host ''

& (Join-Path $PSScriptRoot 'launch-stream.ps1') -HubOnly
exit $LASTEXITCODE
