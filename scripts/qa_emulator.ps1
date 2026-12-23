[CmdletBinding()]
param(
    [string]$Serial = "",
    [string]$ApkPath = "",
    [string]$PackageName = "com.spofy.app",
    [string]$OutDir = "",
    [switch]$Install,
    [switch]$ClearLogcat,
    [switch]$DumpUi,
    [switch]$Screenshot,
    [switch]$Logcat,
    [ValidateRange(0, 100000)]
    [int]$LogLines = 200
)

Set-StrictMode -Version Latest
$ErrorActionPreference = "Stop"

function Fail-Exit {
    param(
        [string]$Message,
        [int]$Code = 1
    )
    [Console]::Error.WriteLine("ERROR: $Message")
    exit $Code
}

$repoRoot = Split-Path -Parent $PSScriptRoot
if ([string]::IsNullOrWhiteSpace($ApkPath)) {
    $ApkPath = Join-Path $repoRoot "app\build\outputs\apk\debug\app-debug.apk"
}
if ([string]::IsNullOrWhiteSpace($OutDir)) {
    $OutDir = Join-Path $env:TEMP "spofy-qa"
}

function Resolve-AdbPath {
    $candidates = @()
    if (-not [string]::IsNullOrWhiteSpace($env:LOCALAPPDATA)) {
        $candidates += (Join-Path $env:LOCALAPPDATA "Android\Sdk\platform-tools\adb.exe")
    }
    if (-not [string]::IsNullOrWhiteSpace($env:ANDROID_SDK_ROOT)) {
        $candidates += (Join-Path $env:ANDROID_SDK_ROOT "platform-tools\adb.exe")
    }
    if (-not [string]::IsNullOrWhiteSpace($env:ANDROID_HOME)) {
        $candidates += (Join-Path $env:ANDROID_HOME "platform-tools\adb.exe")
    }

    foreach ($candidate in $candidates) {
        if (Test-Path -LiteralPath $candidate) {
            return $candidate
        }
    }

    $cmd = Get-Command adb -ErrorAction SilentlyContinue
    if ($null -ne $cmd) {
        return $cmd.Source
    }

    return $null
}

$adb = Resolve-AdbPath
if ([string]::IsNullOrWhiteSpace($adb)) {
    Fail-Exit "adb.exe not found in LOCALAPPDATA, ANDROID_SDK_ROOT, ANDROID_HOME, or PATH." 1
}

if (-not [string]::IsNullOrWhiteSpace($Serial) -and ($Serial -notmatch '^emulator-[0-9]+\z')) {
    Write-Host "SAFETY GUARD: Refusing to run against non-emulator device '$Serial'. Only emulator-* serials are permitted." -ForegroundColor Red
    exit 2
}

$rawDevices = & $adb devices
$ec = $LASTEXITCODE
if ($ec -ne 0) {
    Fail-Exit "Failed to execute '$adb devices' (exit code $ec)." $ec
}

$onlineDevices = @()
if ($null -ne $rawDevices) {
    foreach ($line in $rawDevices) {
        if ($line -match '^(\S+)\s+device\r?\z') {
            $onlineDevices += $Matches[1]
        }
    }
}

$emulators = @($onlineDevices | Where-Object { $_ -match '^emulator-[0-9]+\z' })
$physical = @($onlineDevices | Where-Object { $_ -notmatch '^emulator-[0-9]+\z' })

if (-not [string]::IsNullOrWhiteSpace($Serial)) {
    if ($onlineDevices -notcontains $Serial) {
        Write-Host "Emulator '$Serial' is not online. Online devices: $($onlineDevices -join ', ')" -ForegroundColor Yellow
        exit 3
    }
    $target = $Serial
} else {
    if ($emulators.Count -eq 0) {
        if ($physical.Count -gt 0) {
            Write-Host "Ignored physical device(s): $($physical -join ', ')" -ForegroundColor DarkYellow
        }
        Write-Host "No running emulator-* device found. Physical devices are intentionally ignored." -ForegroundColor Yellow
        exit 3
    }
    if ($emulators.Count -gt 1) {
        Write-Host "Multiple emulators online ($($emulators -join ', ')). Please specify -Serial." -ForegroundColor Yellow
        exit 3
    }
    $target = $emulators[0]
}

Write-Host "Using adb: $adb"
Write-Host "Target emulator: $target (package: $PackageName)"

$hasExplicitAction = $Install -or $ClearLogcat -or $DumpUi -or $Screenshot -or $Logcat
if (-not $hasExplicitAction) {
    $Logcat = $true
}

if ($Install) {
    if (-not (Test-Path -LiteralPath $ApkPath)) {
        Fail-Exit "APK not found: $ApkPath" 1
    }
    Write-Host "Installing APK: $ApkPath"
    & $adb -s $target install -r $ApkPath
    $ec = $LASTEXITCODE
    if ($ec -ne 0) {
        Fail-Exit "adb install failed (exit code $ec)." $ec
    }
}

if ($ClearLogcat) {
    Write-Host "Clearing logcat buffer on $target..."
    & $adb -s $target logcat -c
    $ec = $LASTEXITCODE
    if ($ec -ne 0) {
        Fail-Exit "adb logcat -c failed (exit code $ec)." $ec
    }
}

if ($DumpUi -or $Screenshot) {
    if (-not (Test-Path -LiteralPath $OutDir)) {
        New-Item -ItemType Directory -Path $OutDir -Force | Out-Null
    }
}

if ($DumpUi) {
    $remoteUi = "/sdcard/spofy_ui.xml"
    $localUi = Join-Path $OutDir "spofy_ui.xml"
    Write-Host "Dumping UI hierarchy to $localUi..."
    & $adb -s $target shell uiautomator dump $remoteUi
    $ec = $LASTEXITCODE
    if ($ec -ne 0) {
        Fail-Exit "uiautomator dump failed (exit code $ec)." $ec
    }
    & $adb -s $target pull $remoteUi $localUi
    $ec = $LASTEXITCODE
    if ($ec -ne 0) {
        Fail-Exit "adb pull UI dump failed (exit code $ec)." $ec
    }
    & $adb -s $target shell rm -f $remoteUi | Out-Null
}

if ($Screenshot) {
    $remotePng = "/sdcard/spofy_screen.png"
    $localPng = Join-Path $OutDir "spofy_screen.png"
    Write-Host "Capturing screenshot to $localPng..."
    & $adb -s $target shell screencap -p $remotePng
    $ec = $LASTEXITCODE
    if ($ec -ne 0) {
        Fail-Exit "screencap failed (exit code $ec)." $ec
    }
    & $adb -s $target pull $remotePng $localPng
    $ec = $LASTEXITCODE
    if ($ec -ne 0) {
        Fail-Exit "adb pull screenshot failed (exit code $ec)." $ec
    }
    & $adb -s $target shell rm -f $remotePng | Out-Null
}

if ($Logcat) {
    $tagPattern = 'SpofyMixAudit|SpofyAudio|SpofyVM|AndroidRuntime|ExoPlayerImplInternal|FATAL'
    $errorPattern = '\s[EF]\s+(SpofyMixAudit|SpofyAudio|SpofyVM|AndroidRuntime|ExoPlayerImplInternal)\b|FATAL EXCEPTION|FATAL signal'
    $allLines = & $adb -s $target logcat -d -v threadtime
    $ec = $LASTEXITCODE
    if ($ec -ne 0) {
        Fail-Exit "adb logcat failed (exit code $ec)." $ec
    }
    $filtered = @()
    if ($null -ne $allLines) {
        $filtered = @($allLines | Select-String -Pattern $tagPattern | ForEach-Object { $_.Line })
    }
    $errorLines = @($filtered | Where-Object { $_ -match $errorPattern })
    $shown = @()
    if ($LogLines -gt 0 -and $filtered.Count -gt 0) {
        if ($filtered.Count -gt $LogLines) {
            $shown = @($filtered[($filtered.Count - $LogLines)..($filtered.Count - 1)])
        } else {
            $shown = @($filtered)
        }
    }

    Write-Host "Filtered logcat matches: $($filtered.Count) (errors: $($errorLines.Count), showing last $($shown.Count))"
    foreach ($entry in $shown) {
        Write-Host $entry
    }
}
