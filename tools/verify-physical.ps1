# FT-Files physical-device smoke check: install, launch, onboarding walk,
# screenshots into docs/evidence/physical-*.png. Serial auto-detected
# (first non-emulator device).
$ErrorActionPreference = "Continue"
$ProjectRoot = Split-Path -Parent $PSScriptRoot
$Adb = "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe"
$Apk = Join-Path $ProjectRoot "app\build\outputs\apk\debug\app-debug.apk"
$Evidence = Join-Path $ProjectRoot "docs\evidence"
New-Item -ItemType Directory -Force $Evidence | Out-Null
$Tmp = Join-Path $env:TEMP "ftfiles-verify-physical"
New-Item -ItemType Directory -Force $Tmp | Out-Null

$deviceLines = (& $Adb devices) | Select-String -Pattern "^(\S+)\s+device$"
$Serial = $null
foreach ($line in $deviceLines) {
    $candidate = $line.Matches[0].Groups[1].Value
    if ($candidate -notlike "emulator-*") { $Serial = $candidate; break }
}
if (-not $Serial) { Write-Host "No physical device found. Devices:"; & $Adb devices; exit 1 }
Write-Host "Physical device: $Serial"
function Adb { & $Adb -s $Serial @args }
function Shot($name) {
    Adb shell screencap -p "/sdcard/$name.png" | Out-Null
    Adb pull "/sdcard/$name.png" (Join-Path $Evidence "$name.png") | Out-Null
    Write-Host "SHOT $name"
}
function Dump-Ui {
    Adb shell uiautomator dump /sdcard/window_dump.xml | Out-Null
    $p = Join-Path $Tmp "window_dump.xml"
    Adb pull /sdcard/window_dump.xml $p | Out-Null
    if (-not (Test-Path $p)) { return $null }
    try { return [xml](Get-Content $p -Raw) } catch { return $null }
}
function Has-Text($text) {
    $ui = Dump-Ui
    if ($null -eq $ui) { return $false }
    foreach ($node in $ui.SelectNodes("//node")) {
        if ($node.GetAttribute("text").Contains($text) -or $node.GetAttribute("content-desc").Contains($text)) { return $true }
    }
    return $false
}
function Wait-Text($text, $timeoutSec = 40) {
    $deadline = (Get-Date).AddSeconds($timeoutSec)
    while ((Get-Date) -lt $deadline) {
        if (Has-Text $text) { return $true }
        Start-Sleep -Milliseconds 900
    }
    Write-Host "WAIT-TIMEOUT '$text'"
    return $false
}
function Tap-ByText($text) {
    $ui = Dump-Ui
    if ($null -eq $ui) { Write-Host "TAP-FAIL '$text'"; return $false }
    foreach ($node in $ui.SelectNodes("//node")) {
        $t = $node.GetAttribute("text"); $d = $node.GetAttribute("content-desc")
        if ($t -eq $text -or $d -eq $text -or $t.Contains($text) -or $d.Contains($text)) {
            $bounds = $node.GetAttribute("bounds")
            if ($bounds -match '\[(\d+),(\d+)\]\[(\d+),(\d+)\]') {
                $x = [int](([int]$Matches[1] + [int]$Matches[3]) / 2)
                $y = [int](([int]$Matches[2] + [int]$Matches[4]) / 2)
                Write-Host "TAP '$text' at $x,$y"
                Adb shell input tap $x $y | Out-Null
                Start-Sleep -Milliseconds 1200
                return $true
            }
        }
    }
    Write-Host "TAP-MISS '$text'"
    return $false
}

Adb install -r $Apk
Adb shell pm clear com.ftfiles.app | Out-Null
Adb shell am start -n com.ftfiles.app/.MainActivity | Out-Null
Wait-Text "Welcome to FT-Files" | Out-Null
Shot "physical-01-welcome"
Tap-ByText "Continue" | Out-Null
Wait-Text "Storage access" | Out-Null
Shot "physical-02-storage"
Adb shell appops set --uid com.ftfiles.app MANAGE_EXTERNAL_STORAGE allow | Out-Null
Adb shell pm grant com.ftfiles.app android.permission.READ_MEDIA_IMAGES 2>$null | Out-Null
Adb shell pm grant com.ftfiles.app android.permission.READ_MEDIA_VIDEO 2>$null | Out-Null
Adb shell pm grant com.ftfiles.app android.permission.READ_MEDIA_AUDIO 2>$null | Out-Null
Adb shell input keyevent 3 | Out-Null
Start-Sleep -Seconds 1
Adb shell am start -n com.ftfiles.app/.MainActivity | Out-Null
Start-Sleep -Seconds 2
Tap-ByText "Continue" | Out-Null
Wait-Text "Appearance" | Out-Null
Tap-ByText "Continue" | Out-Null
Wait-Text "Enter FT-Files" | Out-Null
Tap-ByText "Enter FT-Files" | Out-Null
Wait-Text "Storage & Files" | Out-Null
Start-Sleep -Seconds 1
Shot "physical-03-home"
Tap-ByText "Android" | Out-Null
Start-Sleep -Seconds 1
Shot "physical-04-android-folders"
Write-Host "PHYSICAL VERIFY DONE"
Adb shell dumpsys activity activities | Select-String -Pattern "mResumedActivity|topResumedActivity" | Select-Object -First 3
