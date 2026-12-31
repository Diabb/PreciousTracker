<#
.SYNOPSIS
    Installs the PreciousTracker Wear OS APK on a watch over ADB WiFi
    (wireless debugging, Android 11+ pairing flow supported by Wear OS 3.5+).

.DESCRIPTION
    Two usage modes:

    1) First time (pairing):
        .\install-watch-wifi.ps1 -ApkPath .\PreciousTracker-wear-vX.Y.Z.apk -Pair
       The script prompts for the pairing IP:port and 6-digit code shown on
       the watch (Developer options > Wireless debugging > Pair new device),
       then for the connection IP:port shown on the Wireless debugging screen.

    2) Already paired (watch shows a connection port):
        .\install-watch-wifi.ps1 -ApkPath .\PreciousTracker-wear-vX.Y.Z.apk -WatchIp 192.168.1.42 -Port 35817
        .\install-watch-wifi.ps1 -ApkPath .\PreciousTracker-wear-vX.Y.Z.apk -WatchIp 192.168.1.42:35817

    The watch and the PC must be on the same WiFi network.
    See docs/SIDELOAD_WATCH_WIFI.md for the full guide and troubleshooting.

.PARAMETER ApkPath
    Path to the Wear OS APK to install (e.g. the *-wear-* asset of a GitHub release).

.PARAMETER WatchIp
    IP address of the watch on the LAN (also accepts IP:port).

.PARAMETER Port
    Connection port shown on the watch under "Wireless debugging" (ephemeral,
    changes after a reboot). Prompted if omitted.

.PARAMETER Pair
    Run the pairing flow first (adb pair). Prompts for PairPort and PairCode
    unless provided.

.PARAMETER PairPort
    Pairing port shown in the watch's "Pair new device" dialog.

.PARAMETER PairCode
    6-digit pairing code shown in the watch's "Pair new device" dialog.

.EXAMPLE
    .\install-watch-wifi.ps1 -ApkPath .\PreciousTracker-wear-vX.Y.Z.apk -Pair

.EXAMPLE
    .\install-watch-wifi.ps1 -ApkPath .\PreciousTracker-wear-vX.Y.Z.apk -WatchIp 192.168.1.42 -Port 35817
#>
[CmdletBinding()]
param(
    [Parameter(Mandatory = $true)]
    [string]$ApkPath,

    [string]$WatchIp,

    [int]$Port = 0,

    [switch]$Pair,

    [int]$PairPort,

    [string]$PairCode
)

Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'

function Find-Adb {
    $cmd = Get-Command adb.exe -ErrorAction SilentlyContinue
    if ($cmd) { return $cmd.Source }

    $candidates = @()
    if ($env:ANDROID_HOME) { $candidates += Join-Path $env:ANDROID_HOME 'platform-tools\adb.exe' }
    if ($env:ANDROID_SDK_ROOT) { $candidates += Join-Path $env:ANDROID_SDK_ROOT 'platform-tools\adb.exe' }
    $candidates += "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe"

    foreach ($c in $candidates) {
        if (Test-Path $c) { return $c }
    }
    throw "adb not found. Install Android platform-tools or set ANDROID_HOME."
}

function Read-RequiredHost([string]$Prompt) {
    $value = Read-Host $Prompt
    if ([string]::IsNullOrWhiteSpace($value)) { throw "Empty value for: $Prompt" }
    return $value.Trim()
}

$adb = Find-Adb
Write-Host "Using adb: $adb" -ForegroundColor DarkGray

if (-not (Test-Path $ApkPath)) { throw "APK not found: $ApkPath" }
$ApkPath = (Resolve-Path $ApkPath).Path

if ([string]::IsNullOrWhiteSpace($WatchIp)) {
    $WatchIp = Read-RequiredHost 'Watch IP address (e.g. 192.168.1.42 or 192.168.1.42:35817)'
}
$WatchIp = $WatchIp.Trim()
if ($WatchIp -match '^([^:]+):(\d+)$') {
    $WatchIp = $Matches[1]
    if ($Port -le 0) { $Port = [int]$Matches[2] }
}

if ($Pair) {
    if (-not $PairPort) { $PairPort = [int](Read-RequiredHost 'Pairing port (shown in the watch pairing dialog)') }
    if ([string]::IsNullOrWhiteSpace($PairCode)) { $PairCode = Read-RequiredHost '6-digit pairing code (shown on the watch)' }

    Write-Host "Pairing with ${WatchIp}:${PairPort} ..."
    & $adb pair "${WatchIp}:${PairPort}" $PairCode
    if ($LASTEXITCODE -ne 0) { throw "adb pair failed (exit $LASTEXITCODE). Check the IP, port and code, then retry." }
}

if ($Port -le 0) {
    $Port = [int](Read-RequiredHost 'Connection port shown under "Wireless debugging" on the watch')
}

$serial = "${WatchIp}:${Port}"
Write-Host "Connecting to $serial ..."
& $adb connect $serial
if ($LASTEXITCODE -ne 0) { throw "adb connect failed (exit $LASTEXITCODE)." }

$devices = & $adb devices
$line = $devices | Select-String -Pattern "^$([regex]::Escape($serial))\s+device\s*$"
if (-not $line) {
    throw "Device $serial not in 'adb devices' as 'device'. Check the watch screen for an authorization prompt, verify the port (it changes after a reboot), and retry."
}

$apkName = Split-Path $ApkPath -Leaf
Write-Host "Installing $apkName on $serial (replace, data kept) ..."
& $adb -s $serial install -r $ApkPath
if ($LASTEXITCODE -ne 0) { throw "adb install failed (exit $LASTEXITCODE)." }

$installed = @(
    & $adb -s $serial shell pm list packages |
        ForEach-Object { ($_ -replace '^package:', '').Trim() } |
        Where-Object { $_ -match '^com\.diabb\.precioustracker(\.debug)?$' }
)
if ($installed.Count -gt 0) {
    $expectedPkg = if ($apkName -match '(debug|staging)') { 'com.diabb.precioustracker.debug' } else { 'com.diabb.precioustracker' }
    $targets = if ($installed -contains $expectedPkg) { @($expectedPkg) } else { $installed }
    foreach ($pkg in $targets) {
        Write-Host "OK: $pkg" -ForegroundColor Green
        $prevEap = $ErrorActionPreference
        try {
            $ErrorActionPreference = 'Continue'
            & $adb -s $serial shell appops set $pkg REQUEST_INSTALL_PACKAGES allow 2>$null
            $appopsExit = $LASTEXITCODE
        } finally {
            $ErrorActionPreference = $prevEap
        }
        if ($appopsExit -eq 0) {
            Write-Host "OK: enabled REQUEST_INSTALL_PACKAGES for $pkg (offline phone-to-watch updates ready)." -ForegroundColor Green
        } else {
            Write-Warning "Could not set appops REQUEST_INSTALL_PACKAGES for $pkg (grant it on the watch if prompted)."
        }
    }
} else {
    Write-Warning "Install returned success but package 'com.diabb.precioustracker' was not listed. Check manually: adb -s $serial shell pm list packages"
}

Write-Host ""
Write-Host "Done. Remember to disable Wireless debugging on the watch when finished" -ForegroundColor Yellow
Write-Host "(Developer options > Wireless debugging > toggle off), especially on untrusted networks."
