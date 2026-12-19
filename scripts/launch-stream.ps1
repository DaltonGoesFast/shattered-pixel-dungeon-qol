<#
.SYNOPSIS
    Launches the SPD Stream Ecosystem 2.0 portable rig in order with a Hub crash-restart watchdog.

.DESCRIPTION
    Startup order:
      1. Stream Hub (FastAPI/uvicorn on 127.0.0.1:5000) + wait for /health
      2. Godot Companion (Main + Vertical + CompanionAudio)
      3. OBS Studio 32.2.2 Portable (--portable)
      4. Streamer.bot
      5. Speaker.bot
      6. Casterlabs Caffeinated

    Built-in watchdog monitors the Stream Hub process, appends timestamped stdout/stderr/lifecycle
    logs to runtime/data/logs/hub.log, automatically restarts Hub in ~1s if it exits unexpectedly,
    and cleanly stops Hub on Ctrl+C without killing OBS or an active stream.

.PARAMETER HubOnly
    Start only the Stream Hub + crash-restart watchdog.

.PARAMETER DryRun
    Print the ordered launch plan, resolved paths, health URL, and watchdog settings without
    starting any processes or modifying files.

.PARAMETER NoObs
    Skip launching portable OBS Studio.

.PARAMETER NoCompanion
    Skip launching the Godot Companion.

.PARAMETER NoBots
    Skip launching Streamer.bot, Speaker.bot, and Casterlabs Caffeinated.

.PARAMETER GodotExe
    Optional explicit path to the Godot 4 executable (otherwise checks $env:GODOT_EXE,
    companion/build/*.exe, or godot4/godot on PATH).

.PARAMETER HealthTimeoutSec
    Seconds to wait for Stream Hub /health before warning (default: 25).

.PARAMETER RestartDelaySec
    Base delay in seconds before restarting Stream Hub after an unexpected crash (default: 1).
#>
[CmdletBinding()]
param(
    [switch]$HubOnly,
    [switch]$DryRun,
    [switch]$NoObs,
    [switch]$NoCompanion,
    [switch]$NoBots,
    [string]$GodotExe = '',
    [int]$HealthTimeoutSec = 25,
    [int]$RestartDelaySec = 1
)

$ErrorActionPreference = 'Stop'
Set-StrictMode -Version Latest

if ($HubOnly) {
    $NoObs = $true
    $NoCompanion = $true
    $NoBots = $true
}

$RepoRoot         = (Resolve-Path -LiteralPath (Join-Path $PSScriptRoot '..')).Path
$RuntimeDir       = Join-Path $RepoRoot 'runtime'
$DataDir          = Join-Path $RuntimeDir 'data'
$LogsDir          = Join-Path $DataDir 'logs'
$ConfigPath       = Join-Path $DataDir 'config.json'
$HubLogPattern    = 'hub-{0}.log'
$CompanionLogPath = Join-Path $LogsDir ("companion-{0}.log" -f (Get-Date -Format 'yyyy-MM-dd_HHmmss'))
$HubOutTempPath   = Join-Path $LogsDir 'hub.stdout.tmp.log'
$HubErrTempPath   = Join-Path $LogsDir 'hub.stderr.tmp.log'

# Resolve Hub host & port from runtime/data/config.json (defaults: 127.0.0.1:5000)
$HubHost = '127.0.0.1'
$HubPort = 5000
if (Test-Path -LiteralPath $ConfigPath) {
    try {
        $cfg = Get-Content -LiteralPath $ConfigPath -Raw -Encoding UTF8 | ConvertFrom-Json
        if ($cfg.host) { $HubHost = [string]$cfg.host }
        if ($cfg.port) { $HubPort = [int]$cfg.port }
    } catch {
        Write-Host "[WARN] Could not parse runtime\data\config.json; using defaults 127.0.0.1:5000." -ForegroundColor Yellow
    }
}
$HealthUrl = "http://{0}:{1}/health" -f $HubHost, $HubPort

function Resolve-HubPython {
    $venvPy = Join-Path $RepoRoot 'hub\.venv\Scripts\python.exe'
    if (Test-Path -LiteralPath $venvPy) {
        return $venvPy
    }
    $sysPy = Get-Command python -ErrorAction SilentlyContinue
    if ($sysPy) {
        return $sysPy.Source
    }
    return $null
}

function Resolve-CompanionLaunch {
    param(
        [string]$OverrideExe,
        [string]$LogFilePath = ''
    )

    $logArgs = if ([string]::IsNullOrWhiteSpace($LogFilePath)) { @() } else { @('--log-file', $LogFilePath) }
    $companionDir = Join-Path $RepoRoot 'companion'
    if (-not [string]::IsNullOrWhiteSpace($OverrideExe) -and (Test-Path -LiteralPath $OverrideExe)) {
        return @{ Exe = $OverrideExe; Args = (@('--path', $companionDir) + $logArgs); WorkDir = $companionDir; Mode = 'explicit' }
    }
    if (-not [string]::IsNullOrWhiteSpace($env:GODOT_EXE) -and (Test-Path -LiteralPath $env:GODOT_EXE)) {
        return @{ Exe = $env:GODOT_EXE; Args = (@('--path', $companionDir) + $logArgs); WorkDir = $companionDir; Mode = 'env:GODOT_EXE' }
    }

    $buildDir = Join-Path $companionDir 'build'
    if (Test-Path -LiteralPath $buildDir) {
        $exported = Get-ChildItem -LiteralPath $buildDir -Filter '*.exe' -File -ErrorAction SilentlyContinue | Select-Object -First 1
        if ($exported) {
            return @{ Exe = $exported.FullName; Args = $logArgs; WorkDir = $buildDir; Mode = 'exported' }
        }
    }

    foreach ($cmdName in @('godot4', 'godot', 'godot-4')) {
        $cmd = Get-Command $cmdName -ErrorAction SilentlyContinue
        if ($cmd) {
            return @{ Exe = $cmd.Source; Args = (@('--path', $companionDir) + $logArgs); WorkDir = $companionDir; Mode = 'PATH' }
        }
    }

    return $null
}

function Resolve-CasterlabsExe {
    $casterDir = Join-Path $RuntimeDir 'casterlabs'
    $primary = Join-Path $casterDir 'Casterlabs-Caffeinated.exe'
    if (Test-Path -LiteralPath $primary) {
        return $primary
    }
    if (Test-Path -LiteralPath $casterDir) {
        $alt = Get-ChildItem -LiteralPath $casterDir -Filter '*Caffeinated*.exe' -Recurse -Depth 2 -File -ErrorAction SilentlyContinue | Select-Object -First 1
        if ($alt) {
            return $alt.FullName
        }
    }
    if (-not [string]::IsNullOrWhiteSpace($env:ProgramFiles)) {
        $updater = Join-Path $env:ProgramFiles 'Casterlabs Caffeinated\Casterlabs-Caffeinated-Updater.exe'
        if (Test-Path -LiteralPath $updater) {
            return $updater
        }
    }
    if (-not [string]::IsNullOrWhiteSpace($env:APPDATA)) {
        $installed = Join-Path $env:APPDATA 'casterlabs-caffeinated\app\Casterlabs-Caffeinated.exe'
        if (Test-Path -LiteralPath $installed) {
            return $installed
        }
    }
    return $primary
}

$HubPython     = Resolve-HubPython
$HubArgs       = @('-m', 'uvicorn', 'hub.app.main:app', '--host', $HubHost, '--port', "$HubPort")
$CompanionSpec = Resolve-CompanionLaunch -OverrideExe $GodotExe -LogFilePath $CompanionLogPath
$ObsExe        = Join-Path $RuntimeDir 'obs-portable\bin\64bit\obs64.exe'
$ObsWorkDir    = Join-Path $RuntimeDir 'obs-portable\bin\64bit'
$SbExe         = Join-Path $RuntimeDir 'streamerbot\Streamer.bot.exe'
$SbWorkDir     = Join-Path $RuntimeDir 'streamerbot'
$SpeakerExe    = Join-Path $RuntimeDir 'speakerbot\Speaker.bot.exe'
$SpeakerWork   = Join-Path $RuntimeDir 'speakerbot'
$CasterExe     = Resolve-CasterlabsExe
$CasterWork    = Split-Path -Parent $CasterExe

function Get-HubLogPath {
    return Join-Path $LogsDir ($HubLogPattern -f (Get-Date -Format 'yyyy-MM-dd'))
}

function Invoke-LogRetention {
    param(
        [string]$Directory,
        [int]$MaxAgeDays = 14,
        [int]$MaxFilesPerPrefix = 20
    )
    if (-not (Test-Path -LiteralPath $Directory)) { return }
    $cutoff = (Get-Date).AddDays(-$MaxAgeDays)
    foreach ($pattern in @('hub-*.log', 'companion-*.log')) {
        $files = @(Get-ChildItem -LiteralPath $Directory -Filter $pattern -File -ErrorAction SilentlyContinue | Sort-Object LastWriteTime -Descending)
        $kept = @()
        foreach ($f in $files) {
            if ($f.LastWriteTime -lt $cutoff) {
                Remove-Item -LiteralPath $f.FullName -Force -ErrorAction SilentlyContinue
            } else {
                $kept += $f
            }
        }
        if ($kept.Count -gt $MaxFilesPerPrefix) {
            foreach ($old in ($kept | Select-Object -Skip $MaxFilesPerPrefix)) {
                Remove-Item -LiteralPath $old.FullName -Force -ErrorAction SilentlyContinue
            }
        }
    }
}

function Write-HubLogLine {
    param(
        [string]$Tag,
        [string]$Message
    )
    $ts = Get-Date -Format 'yyyy-MM-dd HH:mm:ss'
    $line = "[{0}] [{1}] {2}" -f $ts, $Tag, $Message
    $utf8NoBom = New-Object System.Text.UTF8Encoding($false)
    [System.IO.File]::AppendAllText((Get-HubLogPath), $line + [Environment]::NewLine, $utf8NoBom)
}

function Open-SharedLogReader {
    param([string]$FilePath)
    if (-not (Test-Path -LiteralPath $FilePath)) {
        return $null
    }
    $fs = New-Object System.IO.FileStream(
        $FilePath,
        [System.IO.FileMode]::Open,
        [System.IO.FileAccess]::Read,
        [System.IO.FileShare]::ReadWrite
    )
    return New-Object System.IO.StreamReader($fs, [System.Text.Encoding]::UTF8)
}

function Drain-ReaderToHubLog {
    param(
        [System.IO.StreamReader]$Reader,
        [string]$Tag
    )
    if ($null -eq $Reader) { return }
    while ($true) {
        $line = $Reader.ReadLine()
        if ($null -eq $line) { break }
        Write-HubLogLine -Tag $Tag -Message $line
    }
}

function Test-HubHealthy {
    param([string]$Url)
    try {
        $resp = Invoke-WebRequest -Uri $Url -Method GET -TimeoutSec 2 -UseBasicParsing -ErrorAction Stop
        return ($resp.StatusCode -eq 200)
    } catch {
        return $false
    }
}

function Wait-HubHealth {
    param(
        [System.Diagnostics.Process]$Process,
        [string]$Url,
        [int]$TimeoutSec
    )
    $deadline = (Get-Date).AddSeconds($TimeoutSec)
    while ((Get-Date) -lt $deadline) {
        if ($Process.HasExited) {
            return $false
        }
        try {
            $resp = Invoke-WebRequest -Uri $Url -Method GET -TimeoutSec 2 -UseBasicParsing -ErrorAction Stop
            if ($resp.StatusCode -eq 200) {
                return $true
            }
        } catch {
            # Hub still booting
        }
        Start-Sleep -Milliseconds 350
    }
    return $false
}

function Start-HubProcess {
    param(
        [string]$PythonExe,
        [string[]]$Arguments,
        [string]$WorkDir
    )
    $utf8NoBom = New-Object System.Text.UTF8Encoding($false)
    [System.IO.File]::WriteAllText($HubOutTempPath, '', $utf8NoBom)
    [System.IO.File]::WriteAllText($HubErrTempPath, '', $utf8NoBom)

    $env:SPD_HUB_WATCHDOG = '1'
    $proc = Start-Process -FilePath $PythonExe `
        -ArgumentList $Arguments `
        -WorkingDirectory $WorkDir `
        -NoNewWindow `
        -RedirectStandardOutput $HubOutTempPath `
        -RedirectStandardError $HubErrTempPath `
        -PassThru
    return $proc
}

function Start-OptionalApp {
    param(
        [string]$Label,
        [string]$ExePath,
        [string[]]$Arguments,
        [string]$WorkDir,
        [string[]]$RunningProcessNames = @()
    )
    if ([string]::IsNullOrWhiteSpace($ExePath) -or (-not (Test-Path -LiteralPath $ExePath))) {
        Write-Host ("    [SKIP] {0}: executable not found ({1})" -f $Label, $ExePath) -ForegroundColor Yellow
        return $null
    }
    $checkNames = @([System.IO.Path]::GetFileNameWithoutExtension($ExePath))
    if ($RunningProcessNames -and $RunningProcessNames.Count -gt 0) {
        $checkNames += $RunningProcessNames
    }
    $existing = Get-Process -ErrorAction SilentlyContinue | Where-Object { $checkNames -contains $_.ProcessName } | Select-Object -First 1
    if ($null -ne $existing) {
        Write-Host ("    [OK] {0}: already running (PID={1})" -f $Label, $existing.Id) -ForegroundColor DarkGreen
        return $null
    }
    Write-Host ("    [START] {0}: {1}" -f $Label, $ExePath) -ForegroundColor Green
    $argString = ''
    if ($Arguments -and $Arguments.Count -gt 0) {
        $quotedArgs = @(foreach ($a in $Arguments) {
            if ($a -match '\s' -and -not ($a.StartsWith('"') -and $a.EndsWith('"'))) {
                '"{0}"' -f $a
            } else {
                $a
            }
        })
        $argString = $quotedArgs -join ' '
    }
    $cmdLine = if ($argString) { '"{0}" {1}' -f $ExePath, $argString } else { '"{0}"' -f $ExePath }
    try {
        # Spawn detached via Win32_Process so closing the Hub console window (X)
        # never terminates Godot Companion, OBS, Casterlabs, or bots.
        $res = Invoke-CimMethod -ClassName Win32_Process -MethodName Create -Arguments @{
            CommandLine      = $cmdLine
            CurrentDirectory = $WorkDir
        } -ErrorAction Stop
        if ($res.ReturnValue -eq 0) {
            return $res.ProcessId
        }
    } catch {
        # Fall back to Start-Process if WMI/CIM is unavailable
    }
    if ($argString) {
        return Start-Process -FilePath $ExePath -ArgumentList $argString -WorkingDirectory $WorkDir -PassThru
    } else {
        return Start-Process -FilePath $ExePath -WorkingDirectory $WorkDir -PassThru
    }
}

# ==============================================================================
# Dry-Run Mode (zero side effects, zero spawned processes)
# ==============================================================================
if ($DryRun) {
    Write-Host "=== SPD Stream Ecosystem 2.0 — Launch Plan (DryRun) ===" -ForegroundColor Cyan
    Write-Host ("RepoRoot:       {0}" -f $RepoRoot)
    Write-Host ("Hub Health URL: {0}" -f $HealthUrl)
    Write-Host ("Hub Log File:   {0}" -f (Get-HubLogPath))
    Write-Host ("Companion Log:  {0}" -f $CompanionLogPath)
    Write-Host ("Retention:      14 days / max 20 files per prefix in {0}" -f $LogsDir)
    Write-Host ("Watchdog:       enabled (restart delay={0}s, Ctrl+C clean stop)" -f $RestartDelaySec)
    Write-Host ""

    $hubStatus = if ($HubPython) { "[FOUND] $HubPython" } else { "[MISSING] run .\scripts\setup.ps1" }
    Write-Host ("  [1/6] Stream Hub:        {0}" -f $hubStatus)
    Write-Host ("        Command:           {0} {1}" -f $HubPython, ($HubArgs -join ' '))
    Write-Host ("        Wait for healthy:  GET {0} (timeout {1}s)" -f $HealthUrl, $HealthTimeoutSec)

    if ($NoCompanion) {
        Write-Host "  [2/6] Godot Companion:   [SKIPPED] (-NoCompanion / -HubOnly)"
    } elseif ($CompanionSpec) {
        Write-Host ("  [2/6] Godot Companion:   [FOUND:{0}] {1} {2}" -f $CompanionSpec.Mode, $CompanionSpec.Exe, ($CompanionSpec.Args -join ' '))
    } else {
        Write-Host "  [2/6] Godot Companion:   [MISSING] pass -GodotExe, set GODOT_EXE, export to companion\build\, or add godot4 to PATH"
    }

    if ($NoObs) {
        Write-Host "  [3/6] OBS 32.2.2:        [SKIPPED] (-NoObs / -HubOnly)"
    } elseif (Test-Path -LiteralPath $ObsExe) {
        Write-Host ("  [3/6] OBS 32.2.2:        [FOUND] {0} --portable" -f $ObsExe)
    } else {
        Write-Host ("  [3/6] OBS 32.2.2:        [MISSING] {0}" -f $ObsExe)
    }

    if ($NoBots) {
        Write-Host "  [4/6] Streamer.bot:      [SKIPPED] (-NoBots / -HubOnly)"
        Write-Host "  [5/6] Speaker.bot:       [SKIPPED] (-NoBots / -HubOnly)"
        Write-Host "  [6/6] Casterlabs:        [SKIPPED] (-NoBots / -HubOnly)"
    } else {
        $sbStatus = if (Test-Path -LiteralPath $SbExe) { "[FOUND] $SbExe" } else { "[MISSING] $SbExe" }
        $spStatus = if (Test-Path -LiteralPath $SpeakerExe) { "[FOUND] $SpeakerExe" } else { "[MISSING] $SpeakerExe" }
        $clStatus = if (Test-Path -LiteralPath $CasterExe) { "[FOUND] $CasterExe" } else { "[MISSING] $CasterExe" }
        Write-Host ("  [4/6] Streamer.bot:      {0}" -f $sbStatus)
        Write-Host ("  [5/6] Speaker.bot:       {0}" -f $spStatus)
        Write-Host ("  [6/6] Casterlabs:        {0}" -f $clStatus)
    }

    Write-Host ""
    Write-Host "DryRun complete — no processes started and no files modified." -ForegroundColor Green
    exit 0
}

# ==============================================================================
# Live Startup Sequence
# ==============================================================================
if (-not (Test-Path -LiteralPath $LogsDir)) {
    New-Item -ItemType Directory -Path $LogsDir -Force | Out-Null
}
Invoke-LogRetention -Directory $LogsDir -MaxAgeDays 14 -MaxFilesPerPrefix 20
if ($null -eq $HubPython) {
    throw "Python executable not found (expected hub\.venv\Scripts\python.exe). Run .\scripts\setup.ps1 first."
}

Write-Host "=== SPD Stream Ecosystem 2.0 — Launching Portable Rig ===" -ForegroundColor Cyan
Write-Host ("    Hub log:       {0}" -f (Get-HubLogPath))
if (-not $NoCompanion) {
    Write-Host ("    Companion log: {0}" -f $CompanionLogPath)
}
Write-HubLogLine -Tag 'WATCHDOG' -Message ("=== Launch session started (RepoRoot={0}) ===" -f $RepoRoot)

$hubProc = $null
$hubAlreadyRunning = $false
$outReader = $null
$errReader = $null
$recentCrashes = New-Object 'System.Collections.Generic.Queue[datetime]'

try {
    # 1. Start Stream Hub (or reuse if already running & healthy)
    Write-Host ""
    Write-Host "[1/6] Checking Stream Hub ($HubHost`:$HubPort)..." -ForegroundColor Cyan
    if (Test-HubHealthy -Url $HealthUrl) {
        $hubAlreadyRunning = $true
        Write-Host ("    [OK] Stream Hub already running and healthy at {0}; reusing existing instance." -f $HealthUrl) -ForegroundColor Green
        Write-HubLogLine -Tag 'WATCHDOG' -Message ("Stream Hub already healthy at {0}; reusing existing instance." -f $HealthUrl)
    } else {
        Write-Host "    Starting Stream Hub..." -ForegroundColor Cyan
        Write-HubLogLine -Tag 'WATCHDOG' -Message ("Starting Stream Hub: {0} {1}" -f $HubPython, ($HubArgs -join ' '))
        $hubProc = Start-HubProcess -PythonExe $HubPython -Arguments $HubArgs -WorkDir $RepoRoot
        $outReader = Open-SharedLogReader -FilePath $HubOutTempPath
        $errReader = Open-SharedLogReader -FilePath $HubErrTempPath

        $healthy = Wait-HubHealth -Process $hubProc -Url $HealthUrl -TimeoutSec $HealthTimeoutSec
        Drain-ReaderToHubLog -Reader $outReader -Tag 'HUB-OUT'
        Drain-ReaderToHubLog -Reader $errReader -Tag 'HUB-ERR'

        if ($healthy) {
            Write-Host ("    [OK] Stream Hub healthy at {0} (PID={1})" -f $HealthUrl, $hubProc.Id) -ForegroundColor Green
            Write-HubLogLine -Tag 'WATCHDOG' -Message ("Stream Hub healthy (PID={0})" -f $hubProc.Id)
        } elseif ($hubProc.HasExited) {
            Write-Host ("    [ERROR] Stream Hub exited during startup (exit code {0}). See {1}" -f $hubProc.ExitCode, (Get-HubLogPath)) -ForegroundColor Red
            Write-HubLogLine -Tag 'WATCHDOG' -Message ("Stream Hub exited during startup (code={0})" -f $hubProc.ExitCode)
            throw "Stream Hub failed to start."
        } else {
            Write-Host ("    [WARN] Stream Hub did not return 200 on {0} within {1}s; continuing startup." -f $HealthUrl, $HealthTimeoutSec) -ForegroundColor Yellow
            Write-HubLogLine -Tag 'WATCHDOG' -Message ("Health check timed out after {0}s; continuing." -f $HealthTimeoutSec)
        }
    }

    # 2. Godot Companion
    if (-not $NoCompanion) {
        Write-Host "[2/6] Launching Godot Companion..." -ForegroundColor Cyan
        if ($CompanionSpec) {
            $null = Start-OptionalApp -Label 'Godot Companion' -ExePath $CompanionSpec.Exe -Arguments $CompanionSpec.Args -WorkDir $CompanionSpec.WorkDir
        } else {
            Write-Host "    [SKIP] Godot Companion: Godot 4 executable not found (set -GodotExe or GODOT_EXE)." -ForegroundColor Yellow
        }
    }

    # 3. OBS Studio 32.2.2 Portable
    if (-not $NoObs) {
        Write-Host "[3/6] Launching OBS Studio 32.2.2 Portable (--portable)..." -ForegroundColor Cyan
        $null = Start-OptionalApp -Label 'OBS Studio Portable' -ExePath $ObsExe -Arguments @('--portable') -WorkDir $ObsWorkDir
    }

    # 4-6. Bots & Casterlabs
    if (-not $NoBots) {
        Write-Host "[4/6] Launching Streamer.bot..." -ForegroundColor Cyan
        $null = Start-OptionalApp -Label 'Streamer.bot' -ExePath $SbExe -Arguments @() -WorkDir $SbWorkDir

        Write-Host "[5/6] Launching Speaker.bot..." -ForegroundColor Cyan
        $null = Start-OptionalApp -Label 'Speaker.bot' -ExePath $SpeakerExe -Arguments @() -WorkDir $SpeakerWork

        Write-Host "[6/6] Launching Casterlabs Caffeinated..." -ForegroundColor Cyan
        $null = Start-OptionalApp -Label 'Casterlabs Caffeinated' -ExePath $CasterExe -Arguments @() -WorkDir $CasterWork -RunningProcessNames @('Casterlabs-Caffeinated')
    }

    if ($hubAlreadyRunning) {
        Write-Host ""
        Write-Host "=== Launch complete (existing Stream Hub & watchdog remain active) ===" -ForegroundColor Green
        return
    }

    # ==========================================================================
    # Hub Crash-Restart Watchdog Loop
    # ==========================================================================
    Write-Host ""
    Write-Host "=== Stream Hub Watchdog Active (Press Ctrl+C to stop Hub cleanly; OBS stays live) ===" -ForegroundColor Green

    while ($true) {
        Drain-ReaderToHubLog -Reader $outReader -Tag 'HUB-OUT'
        Drain-ReaderToHubLog -Reader $errReader -Tag 'HUB-ERR'

        if ($hubProc.HasExited) {
            $exitCode = $hubProc.ExitCode
            $now = Get-Date
            $recentCrashes.Enqueue($now)
            while ($recentCrashes.Count -gt 0 -and (($now - $recentCrashes.Peek()).TotalSeconds -gt 20)) {
                $null = $recentCrashes.Dequeue()
            }

            $delay = if ($recentCrashes.Count -ge 5) { 5 } else { [Math]::Max(1, $RestartDelaySec) }
            $msg = "Stream Hub exited unexpectedly (code=$exitCode). Restarting in ${delay}s..."
            Write-Host ("[{0}] [WATCHDOG] {1}" -f (Get-Date -Format 'HH:mm:ss'), $msg) -ForegroundColor Yellow
            Write-HubLogLine -Tag 'WATCHDOG' -Message $msg

            if ($null -ne $outReader) { $outReader.Dispose(); $outReader = $null }
            if ($null -ne $errReader) { $errReader.Dispose(); $errReader = $null }

            Start-Sleep -Seconds $delay

            $hubProc = Start-HubProcess -PythonExe $HubPython -Arguments $HubArgs -WorkDir $RepoRoot
            $outReader = Open-SharedLogReader -FilePath $HubOutTempPath
            $errReader = Open-SharedLogReader -FilePath $HubErrTempPath

            $reHealthy = Wait-HubHealth -Process $hubProc -Url $HealthUrl -TimeoutSec $HealthTimeoutSec
            Drain-ReaderToHubLog -Reader $outReader -Tag 'HUB-OUT'
            Drain-ReaderToHubLog -Reader $errReader -Tag 'HUB-ERR'

            if ($reHealthy) {
                $okMsg = "Stream Hub recovered and healthy (PID=$($hubProc.Id))."
                Write-Host ("[{0}] [WATCHDOG] {1}" -f (Get-Date -Format 'HH:mm:ss'), $okMsg) -ForegroundColor Green
                Write-HubLogLine -Tag 'WATCHDOG' -Message $okMsg
            } else {
                Write-HubLogLine -Tag 'WATCHDOG' -Message ("Stream Hub restarted (PID={0}), health pending." -f $hubProc.Id)
            }
        }

        Start-Sleep -Milliseconds 500
    }
} finally {
    if (-not $hubAlreadyRunning) {
        Write-Host ""
        Write-Host "[WATCHDOG] Stopping Stream Hub cleanly..." -ForegroundColor Cyan
        if ($null -ne $hubProc -and (-not $hubProc.HasExited)) {
            try {
                $null = $hubProc.CloseMainWindow()
                if (-not $hubProc.WaitForExit(3000)) {
                    $hubProc.Kill()
                    $null = $hubProc.WaitForExit(3000)
                }
            } catch {
                # Process may already have exited
            }
        }
        Drain-ReaderToHubLog -Reader $outReader -Tag 'HUB-OUT'
        Drain-ReaderToHubLog -Reader $errReader -Tag 'HUB-ERR'
        if ($null -ne $outReader) { $outReader.Dispose() }
        if ($null -ne $errReader) { $errReader.Dispose() }
        if (Test-Path -LiteralPath $LogsDir) {
            Write-HubLogLine -Tag 'WATCHDOG' -Message '=== Watchdog stopped cleanly ==='
        }
        Write-Host "[WATCHDOG] Stream Hub stopped." -ForegroundColor Green
    }
}
