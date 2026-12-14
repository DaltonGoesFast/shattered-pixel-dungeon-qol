<#
.SYNOPSIS
    Bootstraps the portable SPD Stream Ecosystem 2.0 runtime rig and hydrates OBS templates.

.DESCRIPTION
    - Resolves repo root dynamically from $PSScriptRoot (zero hardcoded user paths).
    - Creates gitignored runtime/ directories.
    - Generates runtime/data/secrets.env (only if missing; NEVER overwrites existing secrets)
      and runtime/data/config.json defaults matching hub/app/config.py.
    - Downloads and extracts OBS Studio 32.2.2 and auto-downloadable OBS plugins from
      stack/manifest.json (prints instructions for manual_check items).
    - Hydrates stack/obs/ templates into runtime/obs-portable/config/obs-studio/ replacing
      {{ROOT}} (forward slashes), {{CASTERLABS_AUTH}}, and {{OBS_WS_PASSWORD}}, and writes
      runtime/obs-portable/portable_mode.txt.
    - Creates hub/.venv and installs hub/requirements.txt (unless -SkipPython or -HydrateOnly).

.PARAMETER SkipDownloads
    Skip downloading and extracting portable apps / OBS plugins from stack/manifest.json.

.PARAMETER HydrateOnly
    Only ensure runtime dirs/templates exist and hydrate stack/obs/ into runtime/obs-portable/.
    Implies -SkipDownloads and -SkipPython.

.PARAMETER SkipPython
    Skip creating hub/.venv and installing hub/requirements.txt.

.PARAMETER ForceConfig
    Overwrite runtime/data/config.json with defaults. Never overwrites runtime/data/secrets.env.
#>
[CmdletBinding()]
param(
    [switch]$SkipDownloads,
    [switch]$HydrateOnly,
    [switch]$SkipPython,
    [switch]$ForceConfig
)

$ErrorActionPreference = 'Stop'
Set-StrictMode -Version Latest

if ($HydrateOnly) {
    $SkipDownloads = $true
    $SkipPython = $true
}

$RepoRoot = (Resolve-Path -LiteralPath (Join-Path $PSScriptRoot '..')).Path
$RootForward = $RepoRoot.Replace('\', '/')

$RuntimeDir     = Join-Path $RepoRoot 'runtime'
$DataDir        = Join-Path $RuntimeDir 'data'
$LogsDir        = Join-Path $DataDir 'logs'
$CacheDir       = Join-Path $RuntimeDir '.cache'
$ObsPortableDir = Join-Path $RuntimeDir 'obs-portable'
$ObsConfigRoot  = Join-Path $ObsPortableDir 'config\obs-studio'
$SbDir          = Join-Path $RuntimeDir 'streamerbot'
$SpeakerDir     = Join-Path $RuntimeDir 'speakerbot'
$CasterDir      = Join-Path $RuntimeDir 'casterlabs'

$SecretsPath    = Join-Path $DataDir 'secrets.env'
$ConfigPath     = Join-Path $DataDir 'config.json'
$ManifestPath   = Join-Path $RepoRoot 'stack\manifest.json'
$ObsTemplateDir = Join-Path $RepoRoot 'stack\obs'
$HubDir         = Join-Path $RepoRoot 'hub'
$HubVenvDir     = Join-Path $HubDir '.venv'
$HubReqsPath    = Join-Path $HubDir 'requirements.txt'

function Write-Step {
    param([string]$Message)
    Write-Host ""
    Write-Host "==> $Message" -ForegroundColor Cyan
}

function Write-Info {
    param([string]$Message)
    Write-Host "    $Message"
}

function Write-WarnLine {
    param([string]$Message)
    Write-Host "    [WARN] $Message" -ForegroundColor Yellow
}

function Ensure-Directory {
    param([string]$Path)
    if (-not (Test-Path -LiteralPath $Path)) {
        New-Item -ItemType Directory -Path $Path -Force | Out-Null
    }
}

function Write-Utf8NoBom {
    param(
        [string]$Path,
        [string]$Content
    )
    $parent = Split-Path -Parent $Path
    if ($parent) {
        Ensure-Directory -Path $parent
    }
    $utf8NoBom = New-Object System.Text.UTF8Encoding($false)
    [System.IO.File]::WriteAllText($Path, $Content, $utf8NoBom)
}

function Parse-SecretsEnv {
    param([string]$Path)
    $map = @{}
    if (-not (Test-Path -LiteralPath $Path)) {
        return $map
    }
    $lines = Get-Content -LiteralPath $Path -Encoding UTF8
    foreach ($line in $lines) {
        if ($null -eq $line) { continue }
        $trimmed = $line.Trim()
        if ($trimmed -eq '' -or $trimmed.StartsWith('#')) { continue }
        if ($trimmed.StartsWith('export ')) {
            $trimmed = $trimmed.Substring(7).Trim()
        }
        $eqIdx = $trimmed.IndexOf('=')
        if ($eqIdx -lt 1) { continue }
        $key = $trimmed.Substring(0, $eqIdx).Trim()
        $val = $trimmed.Substring($eqIdx + 1).Trim()
        if ($val.Length -ge 2) {
            if (($val.StartsWith('"') -and $val.EndsWith('"')) -or ($val.StartsWith("'") -and $val.EndsWith("'"))) {
                $val = $val.Substring(1, $val.Length - 2)
            }
        }
        if ($key -ne '') {
            $map[$key] = $val
        }
    }
    return $map
}

function Extract-QueryParam {
    param(
        [string]$Url,
        [string]$ParamName
    )
    if ([string]::IsNullOrWhiteSpace($Url)) { return '' }
    $qIdx = $Url.IndexOf('?')
    if ($qIdx -lt 0 -or $qIdx -ge ($Url.Length - 1)) { return '' }
    $query = $Url.Substring($qIdx + 1)
    $parts = $query.Split('&')
    foreach ($p in $parts) {
        $kv = $p.Split('=', 2)
        if ($kv.Length -eq 2 -and $kv[0].Equals($ParamName, [System.StringComparison]::OrdinalIgnoreCase)) {
            return [System.Uri]::UnescapeDataString($kv[1]).Trim()
        }
    }
    return ''
}

function Expand-ZipSafe {
    param(
        [string]$ZipPath,
        [string]$DestinationDir
    )
    Ensure-Directory -Path $DestinationDir
    Add-Type -AssemblyName System.IO.Compression.FileSystem
    $archive = [System.IO.Compression.ZipFile]::OpenRead($ZipPath)
    try {
        foreach ($entry in $archive.Entries) {
            $rel = $entry.FullName.Replace('/', '\')
            if ([string]::IsNullOrWhiteSpace($rel)) { continue }
            $destPath = Join-Path $DestinationDir $rel
            if ($entry.FullName.EndsWith('/')) {
                Ensure-Directory -Path $destPath
            } else {
                $destParent = Split-Path -Parent $destPath
                if ($destParent) { Ensure-Directory -Path $destParent }
                [System.IO.Compression.ZipFileExtensions]::ExtractToFile($entry, $destPath, $true)
            }
        }
    } finally {
        $archive.Dispose()
    }
}

function Invoke-ManifestDownload {
    param(
        [psobject]$Item,
        [string]$CacheRoot,
        [string]$RepoRootPath
    )
    $itemId   = [string]$Item.id
    $itemName = [string]$Item.name
    $targetRel = [string]$Item.target_dir
    $targetAbs = Join-Path $RepoRootPath ($targetRel.Replace('/', '\'))
    Ensure-Directory -Path $targetAbs

    if ($Item.manual_check -eq $true) {
        Write-WarnLine ("[MANUAL] {0} ({1}) -> {2}" -f $itemName, $Item.version, $targetRel)
        Write-Info     ("URL:   {0}" -f $Item.download_url)
        if ($Item.notes) {
            Write-Info ("Notes: {0}" -f $Item.notes)
        }
        return
    }

    if ([string]::IsNullOrWhiteSpace([string]$Item.download_url)) {
        Write-WarnLine ("Skipping {0}: no download_url in manifest." -f $itemName)
        return
    }

    $markerPath = Join-Path $targetAbs (".installed-{0}-{1}.marker" -f $itemId, $Item.version)
    if (Test-Path -LiteralPath $markerPath) {
        Write-Info ("[OK] {0} {1} already installed." -f $itemName, $Item.version)
        return
    }

    Ensure-Directory -Path $CacheRoot
    $zipFile = Join-Path $CacheRoot ("{0}-{1}.zip" -f $itemId, $Item.version)

    if (-not (Test-Path -LiteralPath $zipFile)) {
        Write-Info ("Downloading {0} {1}..." -f $itemName, $Item.version)
        try {
            $prevProgress = $ProgressPreference
            $ProgressPreference = 'SilentlyContinue'
            Invoke-WebRequest -Uri $Item.download_url -OutFile $zipFile -UseBasicParsing -TimeoutSec 180
        } finally {
            $ProgressPreference = $prevProgress
        }
    } else {
        Write-Info ("Using cached archive {0}" -f (Split-Path -Leaf $zipFile))
    }

    Write-Info ("Extracting {0} -> {1}" -f $itemName, $targetRel)
    Expand-ZipSafe -ZipPath $zipFile -DestinationDir $targetAbs
    Write-Utf8NoBom -Path $markerPath -Content ("installed={0}`nurl={1}`n" -f (Get-Date -Format 'o'), $Item.download_url)
}

function Hydrate-TemplateFile {
    param(
        [string]$SourceFile,
        [string]$DestFile,
        [string]$RootForwardPath,
        [string]$CasterlabsAuth,
        [string]$ObsWsPassword,
        [ref]$MissingSecretWarnings
    )
    $textExts = @('.json', '.ini', '.cfg', '.txt', '.xml')
    $ext = [System.IO.Path]::GetExtension($SourceFile).ToLowerInvariant()
    $destParent = Split-Path -Parent $DestFile
    if ($destParent) { Ensure-Directory -Path $destParent }

    if ($textExts -contains $ext) {
        $content = [System.IO.File]::ReadAllText($SourceFile, [System.Text.Encoding]::UTF8)
        $content = $content.Replace('{{ROOT}}', $RootForwardPath)

        if ($content.Contains('{{CASTERLABS_AUTH}}')) {
            if (-not [string]::IsNullOrWhiteSpace($CasterlabsAuth)) {
                $content = $content.Replace('{{CASTERLABS_AUTH}}', $CasterlabsAuth)
            } else {
                $MissingSecretWarnings.Value += "CASTERLABS_AUTH (referenced in $(Split-Path -Leaf $SourceFile))"
            }
        }

        if ($content.Contains('{{OBS_WS_PASSWORD}}')) {
            if (-not [string]::IsNullOrWhiteSpace($ObsWsPassword)) {
                $content = $content.Replace('{{OBS_WS_PASSWORD}}', $ObsWsPassword)
            } else {
                $MissingSecretWarnings.Value += "OBS_WS_PASSWORD (referenced in $(Split-Path -Leaf $SourceFile))"
            }
        }

        Write-Utf8NoBom -Path $DestFile -Content $content
    } else {
        Copy-Item -LiteralPath $SourceFile -Destination $DestFile -Force
    }
}

function Find-PythonCommand {
    $pyCmd = Get-Command python -ErrorAction SilentlyContinue
    if ($pyCmd) {
        return @{ Exe = $pyCmd.Source; BaseArgs = @() }
    }
    $pyLauncher = Get-Command py -ErrorAction SilentlyContinue
    if ($pyLauncher) {
        return @{ Exe = $pyLauncher.Source; BaseArgs = @('-3') }
    }
    return $null
}

# ==============================================================================
# Step 1: Create runtime directory structure
# ==============================================================================
Write-Step "Creating runtime directories under $RepoRoot"
foreach ($dir in @(
    $RuntimeDir,
    $DataDir,
    $LogsDir,
    $ObsPortableDir,
    (Join-Path $ObsConfigRoot 'basic\scenes'),
    (Join-Path $ObsConfigRoot 'basic\profiles\SPD'),
    $SbDir,
    $SpeakerDir,
    $CasterDir
)) {
    Ensure-Directory -Path $dir
    Write-Info ("Ensured: {0}" -f $dir.Substring($RepoRoot.Length).TrimStart('\'))
}

# ==============================================================================
# Step 2: Generate runtime/data/secrets.env (never overwrite!) and config.json
# ==============================================================================
Write-Step "Ensuring runtime/data/secrets.env and runtime/data/config.json"

if (-not (Test-Path -LiteralPath $SecretsPath)) {
    $secretsTemplate = @"
# ==============================================================================
# SPD Stream Ecosystem 2.0 — Local Secrets (GITIGNORED — NEVER COMMIT!)
# ==============================================================================
# Fill in your values below, then re-run:
#   .\scripts\setup.ps1 -HydrateOnly
# to hydrate OBS templates with {{CASTERLABS_AUTH}} and {{OBS_WS_PASSWORD}}.

# --- OBS WebSocket v5 (127.0.0.1:4455) ---
OBS_WS_PASSWORD=

# --- Casterlabs Caffeinated KOI WebSocket (TikTok chat, gifts, follows, viewers) ---
# Paste either the full Caffeinated widget URL OR the individual fields below.
CASTERLABS_WIDGET_URL=
CASTERLABS_PLUGIN_ID=
CASTERLABS_WIDGET_ID=
CASTERLABS_AUTH=
CASTERLABS_PORT=8092

# --- Twitch Helix API (Viewer Counts) ---
TWITCH_CLIENT_ID=
TWITCH_CLIENT_SECRET=
TWITCH_CHANNEL=

# --- YouTube Data API v3 (Viewer Counts) ---
YOUTUBE_API_KEY=
YOUTUBE_CHANNEL_ID=

# --- Play Along Relay ---
PLAY_ALONG_TOKEN=
"@
    Write-Utf8NoBom -Path $SecretsPath -Content $secretsTemplate
    Write-Info "Created template: runtime\data\secrets.env (fill in your credentials)."
} else {
    Write-Info "Preserved existing: runtime\data\secrets.env (never overwritten)."
}

if ((-not (Test-Path -LiteralPath $ConfigPath)) -or $ForceConfig) {
    $defaultCfg = [ordered]@{
        host                     = '127.0.0.1'
        port                     = 5000
        game_ws_url              = 'ws://127.0.0.1:5001'
        obs_ws_url               = 'ws://127.0.0.1:4455'
        casterlabs_port          = 8092
        tiktok_cents_per_coin    = 0.5
        game_command_timeout_sec = 5.0
        viewer_poll_interval_sec = 30.0
        enable_outbound_bridges  = $true
        bot_username             = 'daltongoesslow'
        commands_doc_url         = 'https://github.com/DaltonGoesFast/shattered-pixel-dungeon-qol/blob/master/COMMANDS.md'
    }
    $cfgJson = ($defaultCfg | ConvertTo-Json -Depth 4) + "`n"
    Write-Utf8NoBom -Path $ConfigPath -Content $cfgJson
    Write-Info "Wrote defaults: runtime\data\config.json"
} else {
    Write-Info "Preserved existing: runtime\data\config.json"
}

# ==============================================================================
# Step 3: Portable downloads from stack/manifest.json
# ==============================================================================
if (-not $SkipDownloads) {
    Write-Step "Processing portable manifest (stack\manifest.json)"
    if (-not (Test-Path -LiteralPath $ManifestPath)) {
        throw "Manifest not found at $ManifestPath"
    }

    [Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12
    $manifest = Get-Content -LiteralPath $ManifestPath -Raw -Encoding UTF8 | ConvertFrom-Json

    if ($manifest.obs) {
        Invoke-ManifestDownload -Item $manifest.obs -CacheRoot $CacheDir -RepoRootPath $RepoRoot
    }
    if ($manifest.obs_plugins) {
        foreach ($plugin in $manifest.obs_plugins) {
            Invoke-ManifestDownload -Item $plugin -CacheRoot $CacheDir -RepoRootPath $RepoRoot
        }
    }
    if ($manifest.apps) {
        foreach ($app in $manifest.apps) {
            Invoke-ManifestDownload -Item $app -CacheRoot $CacheDir -RepoRootPath $RepoRoot
        }
    }
} else {
    Write-Step "Skipping portable downloads (-SkipDownloads / -HydrateOnly)"
}

# ==============================================================================
# Step 4: OBS portable mode marker + template hydration
# ==============================================================================
Write-Step "Hydrating OBS portable config into runtime\obs-portable\config\obs-studio"

$portableModeFile = Join-Path $ObsPortableDir 'portable_mode.txt'
if (-not (Test-Path -LiteralPath $portableModeFile)) {
    Write-Utf8NoBom -Path $portableModeFile -Content "# Enables OBS Studio portable mode (config stored in runtime/obs-portable/config/).`n"
    Write-Info "Created: runtime\obs-portable\portable_mode.txt"
} else {
    Write-Info "Verified: runtime\obs-portable\portable_mode.txt"
}

$secrets = Parse-SecretsEnv -Path $SecretsPath
$casterAuth = ''
if ($secrets.ContainsKey('CASTERLABS_AUTH')) { $casterAuth = $secrets['CASTERLABS_AUTH'] }
if ([string]::IsNullOrWhiteSpace($casterAuth) -and $secrets.ContainsKey('CASTERLABS_WIDGET_URL')) {
    $casterAuth = Extract-QueryParam -Url $secrets['CASTERLABS_WIDGET_URL'] -ParamName 'authorization'
}
$obsWsPass = ''
if ($secrets.ContainsKey('OBS_WS_PASSWORD')) { $obsWsPass = $secrets['OBS_WS_PASSWORD'] }

$missingWarnings = @()
$hydratedCount = 0

if (Test-Path -LiteralPath $ObsTemplateDir) {
    # 4a. Top-level scene collection template (stack/obs/New_for_32.json or any *.json directly in stack/obs/)
    $topScenes = Get-ChildItem -LiteralPath $ObsTemplateDir -File -Filter '*.json' -ErrorAction SilentlyContinue
    foreach ($sceneFile in $topScenes) {
        $destScene = Join-Path $ObsConfigRoot ("basic\scenes\" + $sceneFile.Name)
        Hydrate-TemplateFile -SourceFile $sceneFile.FullName -DestFile $destScene `
            -RootForwardPath $RootForward -CasterlabsAuth $casterAuth -ObsWsPassword $obsWsPass `
            -MissingSecretWarnings ([ref]$missingWarnings)
        $hydratedCount++
        Write-Info ("Hydrated scene: {0} -> basic\scenes\{0}" -f $sceneFile.Name)
    }

    # 4b. Structured basic/ and plugin_config/ templates (e.g. stack/obs/basic/profiles/SPD/*, stack/obs/basic/scenes/*)
    foreach ($subFolder in @('basic', 'plugin_config')) {
        $srcSub = Join-Path $ObsTemplateDir $subFolder
        if (-not (Test-Path -LiteralPath $srcSub)) { continue }

        $files = Get-ChildItem -LiteralPath $srcSub -Recurse -File -ErrorAction SilentlyContinue
        foreach ($f in $files) {
            if ($f.Name -eq '.gitkeep') { continue }
            if ($f.Name -ieq 'service.json') {
                Write-WarnLine "Skipping service.json (stream keys must never be tracked in stack/obs/)."
                continue
            }
            $relSub = $f.FullName.Substring($ObsTemplateDir.Length).TrimStart('\')
            $destPath = Join-Path $ObsConfigRoot $relSub
            Hydrate-TemplateFile -SourceFile $f.FullName -DestFile $destPath `
                -RootForwardPath $RootForward -CasterlabsAuth $casterAuth -ObsWsPassword $obsWsPass `
                -MissingSecretWarnings ([ref]$missingWarnings)
            $hydratedCount++
            Write-Info ("Hydrated: {0}" -f $relSub)
        }
    }
}

if ($hydratedCount -eq 0) {
    Write-Info "No OBS template files found in stack\obs\ yet (run scripts\migrate_v1.py first to populate sanitized templates)."
} else {
    Write-Info ("Hydrated {0} OBS template file(s)." -f $hydratedCount)
}

if ($missingWarnings.Count -gt 0) {
    $uniqueWarnings = $missingWarnings | Select-Object -Unique
    Write-WarnLine "Some placeholders remain unhydrated because secrets.env is blank:"
    foreach ($w in $uniqueWarnings) {
        Write-WarnLine ("  - {0}" -f $w)
    }
    Write-Info "Fill runtime\data\secrets.env and re-run: .\scripts\setup.ps1 -HydrateOnly"
}

# ==============================================================================
# Step 5: Python virtual environment for Stream Hub (hub/.venv)
# ==============================================================================
if (-not $SkipPython) {
    Write-Step "Setting up Python virtual environment (hub\.venv)"
    $venvPython = Join-Path $HubVenvDir 'Scripts\python.exe'

    if (-not (Test-Path -LiteralPath $venvPython)) {
        $pyInfo = Find-PythonCommand
        if ($null -eq $pyInfo) {
            throw "Python 3 not found on PATH. Install Python 3.11+ or pass -SkipPython."
        }
        Write-Info ("Creating venv with {0}..." -f $pyInfo.Exe)
        $venvArgs = @()
        $venvArgs += $pyInfo.BaseArgs
        $venvArgs += @('-m', 'venv', $HubVenvDir)
        & $pyInfo.Exe @venvArgs
        if ($LASTEXITCODE -ne 0) {
            throw "Failed to create hub\.venv (exit code $LASTEXITCODE)."
        }
    } else {
        Write-Info "Existing venv found: hub\.venv"
    }

    if (Test-Path -LiteralPath $HubReqsPath) {
        Write-Info "Installing hub\requirements.txt..."
        & $venvPython -m pip install --disable-pip-version-check -r $HubReqsPath
        if ($LASTEXITCODE -ne 0) {
            throw "pip install failed (exit code $LASTEXITCODE)."
        }
        Write-Info "Hub Python dependencies installed."
    } else {
        Write-WarnLine "hub\requirements.txt not found yet; skipped pip install."
    }
} else {
    Write-Step "Skipping Python venv setup (-SkipPython / -HydrateOnly)"
}

Write-Step "Setup complete!"
Write-Info "Next steps:"
Write-Info "  1. Fill credentials in runtime\data\secrets.env (if not already done)."
Write-Info "  2. Complete any [MANUAL] downloads listed above (Streamer.bot, Speaker.bot, Casterlabs, jrDockie, Stream Deck OBS)."
Write-Info "  3. Launch the rig: .\scripts\launch-stream.ps1 (or test with -DryRun)."
