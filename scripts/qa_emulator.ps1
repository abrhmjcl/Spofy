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

    $cmd = Get-Command adb -CommandType Application -ErrorAction SilentlyContinue
    if ($null -ne $cmd) {
        return $cmd.Source
    }

    return $null
}

$adb = Resolve-AdbPath
if ([string]::IsNullOrWhiteSpace($adb)) {
    Fail-Exit "adb.exe not found in LOCALAPPDATA, ANDROID_SDK_ROOT, ANDROID_HOME, or PATH." 1
}

if ($PSBoundParameters.ContainsKey("Serial")) {
    if ([string]::IsNullOrWhiteSpace($Serial) -or ($Serial -cnotmatch '^emulator-[0-9]+\z')) {
        Write-Host "SAFETY GUARD: Refusing to run against non-emulator device '$Serial'. Only lowercase emulator-* serials are permitted." -ForegroundColor Red
        exit 2
    }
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

$emulators = @($onlineDevices | Where-Object { $_ -cmatch '^emulator-[0-9]+\z' })
$physical = @($onlineDevices | Where-Object { $_ -cnotmatch '^emulator-[0-9]+\z' })

if ($PSBoundParameters.ContainsKey("Serial")) {
    $exactMatch = $onlineDevices | Where-Object { $_ -ceq $Serial } | Select-Object -First 1
    if ($null -eq $exactMatch) {
        Write-Host "Emulator '$Serial' is not online. Online devices: $($onlineDevices -join ', ')" -ForegroundColor Yellow
        exit 3
    }
    $target = $exactMatch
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
    $dumpFailed = $false
    try {
        & $adb -s $target shell rm -f $remoteUi | Out-Null
        $prevEap = $ErrorActionPreference
        $ErrorActionPreference = "Continue"
        try {
            $dumpOut = @(& $adb -s $target shell uiautomator dump $remoteUi 2>&1)
            $ec = $LASTEXITCODE
        } finally {
            $ErrorActionPreference = $prevEap
        }
        foreach ($line in $dumpOut) {
            Write-Host $line
        }
        if ($ec -ne 0) {
            $dumpFailed = $true
            Fail-Exit "uiautomator dump failed (exit code $ec)." $ec
        }
        if (($dumpOut -join "`n") -match '(?i)\bERROR:|Permission denied|could not get idle state') {
            $dumpFailed = $true
            Fail-Exit "uiautomator dump reported an error despite exit code 0." 1
        }
        & $adb -s $target pull $remoteUi $localUi
        $ec = $LASTEXITCODE
        if ($ec -ne 0) {
            $dumpFailed = $true
            Fail-Exit "adb pull UI dump failed (exit code $ec)." $ec
        }
    } finally {
        & $adb -s $target shell rm -f $remoteUi | Out-Null
        $rmEc = $LASTEXITCODE
        if (-not $dumpFailed -and $rmEc -ne 0) {
            Fail-Exit "Failed to remove remote UI dump '$remoteUi' (exit code $rmEc)." $rmEc
        }
    }
}

if ($Screenshot) {
    $remotePng = "/sdcard/spofy_screen.png"
    $localPng = Join-Path $OutDir "spofy_screen.png"
    Write-Host "Capturing screenshot to $localPng..."
    $capFailed = $false
    try {
        & $adb -s $target shell rm -f $remotePng | Out-Null
        $prevEap = $ErrorActionPreference
        $ErrorActionPreference = "Continue"
        try {
            $capOut = @(& $adb -s $target shell screencap -p $remotePng 2>&1)
            $ec = $LASTEXITCODE
        } finally {
            $ErrorActionPreference = $prevEap
        }
        foreach ($line in $capOut) {
            Write-Host $line
        }
        if ($ec -ne 0) {
            $capFailed = $true
            Fail-Exit "screencap failed (exit code $ec)." $ec
        }
        if (($capOut -join "`n") -match '(?i)Error opening file|Permission denied|\bERROR:|Failed') {
            $capFailed = $true
            Fail-Exit "screencap reported an error despite exit code 0." 1
        }
        & $adb -s $target pull $remotePng $localPng
        $ec = $LASTEXITCODE
        if ($ec -ne 0) {
            $capFailed = $true
            Fail-Exit "adb pull screenshot failed (exit code $ec)." $ec
        }
    } finally {
        & $adb -s $target shell rm -f $remotePng | Out-Null
        $rmEc = $LASTEXITCODE
        if (-not $capFailed -and $rmEc -ne 0) {
            Fail-Exit "Failed to remove remote screenshot '$remotePng' (exit code $rmEc)." $rmEc
        }
    }
}

if ($Logcat) {
    $tagPattern = 'SpofyMixAudit|SpofyAudio|SpofyVM|AndroidRuntime|ExoPlayerImplInternal|FATAL'
    $errorPattern = '^\d{2}-\d{2}\s+\d{2}:\d{2}:\d{2}\.\d{3}\s+\d+\s+\d+\s+[EF]\s+(?:(?:SpofyMixAudit|SpofyAudio|SpofyVM|AndroidRuntime|ExoPlayerImplInternal)(?:\s|:)|[^:]*:\s*(?:FATAL EXCEPTION|FATAL signal))'
    $allLines = & $adb -s $target logcat -d -v threadtime
    $ec = $LASTEXITCODE
    if ($ec -ne 0) {
        Fail-Exit "adb logcat failed (exit code $ec)." $ec
    }
    $filtered = @()
    if ($null -ne $allLines) {
        $filtered = @($allLines | Select-String -Pattern $tagPattern | ForEach-Object { $_.Line })
    }
    $errorLines = @($filtered | Where-Object { $_ -cmatch $errorPattern })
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
