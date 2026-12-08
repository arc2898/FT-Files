# FT-Files emulator verification: boots the AVD (via WMI so the emulator does
# not inherit this shell's job object), installs the debug APK, seeds real
# files, walks the UI with uiautomator-derived taps and captures screenshots
# into docs/evidence/. Safe to re-run.
$ErrorActionPreference = "Continue"
$ProjectRoot = Split-Path -Parent $PSScriptRoot
$Adb = "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe"
$Emulator = "$env:LOCALAPPDATA\Android\Sdk\emulator\emulator.exe"
$Apk = Join-Path $ProjectRoot "app\build\outputs\apk\debug\app-debug.apk"
$Evidence = Join-Path $ProjectRoot "docs\evidence"
New-Item -ItemType Directory -Force $Evidence | Out-Null
$Tmp = Join-Path $env:TEMP "ftfiles-verify"
New-Item -ItemType Directory -Force $Tmp | Out-Null

$Serial = "emulator-5554"
function Adb { & $Adb -s $Serial @args }
function Shot($name) {
    Adb shell screencap -p "/sdcard/$name.png" | Out-Null
    Adb pull "/sdcard/$name.png" (Join-Path $Evidence "$name.png") | Out-Null
    Write-Host "SHOT $name -> docs/evidence/$name.png"
}
function Tap-ByText($text) {
    Adb shell uiautomator dump /sdcard/window_dump.xml | Out-Null
    $xmlPath = Join-Path $Tmp "window_dump.xml"
    Adb pull /sdcard/window_dump.xml $xmlPath | Out-Null
    $ui = $null
    try { [xml]$ui = Get-Content $xmlPath -Raw } catch { Write-Host "TAP-FAIL(no xml) $text"; return $false }
    if ($null -eq $ui) { Write-Host "TAP-FAIL(null xml) $text"; return $false }
    $nodes = $ui.SelectNodes("//node")
    foreach ($node in $nodes) {
        $t = $node.GetAttribute("text"); $d = $node.GetAttribute("content-desc")
        if ($t -eq $text -or $d -eq $text -or $t.Contains($text) -or $d.Contains($text)) {
            $bounds = $node.GetAttribute("bounds")
            if ($bounds -match '\[(\d+),(\d+)\]\[(\d+),(\d+)\]') {
                $x = [int](([int]$Matches[1] + [int]$Matches[3]) / 2)
                $y = [int](([int]$Matches[2] + [int]$Matches[4]) / 2)
                Write-Host "TAP '$text' at $x,$y"
                Adb shell input tap $x $y | Out-Null
                Start-Sleep -Milliseconds 900
                return $true
            }
        }
    }
    Write-Host "TAP-MISS '$text'"
    return $false
}
function Wait-Text($text, $timeoutSec = 40) {
    $deadline = (Get-Date).AddSeconds($timeoutSec)
    while ((Get-Date) -lt $deadline) {
        if (Has-Text $text) { return $true }
        Start-Sleep -Milliseconds 800
    }
    Write-Host "WAIT-TIMEOUT '$text'"
    return $false
}
function Has-Text($text) {
    Adb shell uiautomator dump /sdcard/window_dump.xml | Out-Null
    $xmlPath = Join-Path $Tmp "window_dump.xml"
    Adb pull /sdcard/window_dump.xml $xmlPath | Out-Null
    $ui = $null
    try { [xml]$ui = Get-Content $xmlPath -Raw } catch { return $false }
    if ($null -eq $ui) { return $false }
    foreach ($node in $ui.SelectNodes("//node")) {
        if ($node.GetAttribute("text").Contains($text) -or $node.GetAttribute("content-desc").Contains($text)) { return $true }
    }
    return $false
}

# --- Boot emulator if needed (via WMI, outside this shell's job) ---
$devices = (Adb devices) -join "`n"
if ($devices -notmatch "emulator-\d+\s+device") {
    Write-Host "Launching emulator via WMI..."
    $cmdLine = "`"$Emulator`" -avd Medium_Phone_API_37.0 -no-window -gpu swiftshader_indirect -no-snapshot -no-boot-anim"
    Invoke-CimMethod -ClassName Win32_Process -MethodName Create -Arguments @{ CommandLine = $cmdLine } | Out-Null
}
& $Adb -s $Serial wait-for-device
for ($i = 0; $i -lt 72; $i++) {
    $boot = (& $Adb -s $Serial shell getprop sys.boot_completed 2>$null)
    if ($boot -and $boot.Trim() -eq "1") { Write-Host "Boot completed"; break }
    Start-Sleep -Seconds 5
}
Start-Sleep -Seconds 3

# --- Seed real files into Download ---
$seedDir = Join-Path $Tmp "seed"
New-Item -ItemType Directory -Force $seedDir | Out-Null
Set-Content -Path (Join-Path $seedDir "ftfiles-readme.txt") -Value "FT-Files device verification seed file. Created $(Get-Date -Format o) on the host and pushed to the emulator as a real file." -Encoding UTF8
Compress-Archive -Path (Join-Path $seedDir "ftfiles-readme.txt") -DestinationPath (Join-Path $seedDir "sample.zip") -Force
Adb shell mkdir -p /sdcard/Download | Out-Null
Adb push (Join-Path $seedDir "ftfiles-readme.txt") /sdcard/Download/ftfiles-readme.txt | Out-Null
Adb push (Join-Path $seedDir "sample.zip") /sdcard/Download/sample.zip | Out-Null

# --- Install fresh ---
Adb uninstall com.ftfiles.app | Out-Null
Adb install $Apk | Out-Null
Write-Host "Installed $Apk"
Adb shell am start -n com.ftfiles.app/.MainActivity | Out-Null
Start-Sleep -Seconds 2
Shot "00-splash-icon"
Wait-Text "Welcome to FT-Files" | Out-Null
Shot "01-onboarding-welcome"

# Continue to storage page, capture denied state
Tap-ByText "Continue" | Out-Null
Wait-Text "Storage access" | Out-Null
Start-Sleep -Seconds 1
Shot "02-storage-permissions"

# Grant all-files + media via adb, then relaunch (ON_RESUME recheck)
Adb shell appops set --uid com.ftfiles.app MANAGE_EXTERNAL_STORAGE allow | Out-Null
Adb shell pm grant com.ftfiles.app android.permission.READ_MEDIA_IMAGES 2>$null | Out-Null
Adb shell pm grant com.ftfiles.app android.permission.READ_MEDIA_VIDEO 2>$null | Out-Null
Adb shell pm grant com.ftfiles.app android.permission.READ_MEDIA_AUDIO 2>$null | Out-Null
Adb shell input keyevent 3 | Out-Null
Start-Sleep -Seconds 1
Adb shell am start -n com.ftfiles.app/.MainActivity | Out-Null
Start-Sleep -Seconds 3
Shot "03-storage-granted"

Tap-ByText "Continue" | Out-Null
Wait-Text "Appearance" | Out-Null
Shot "04-appearance"
Tap-ByText "Continue" | Out-Null
Wait-Text "Enter FT-Files" | Out-Null
Shot "05-finish"
Tap-ByText "Enter FT-Files" | Out-Null
Wait-Text "Storage & Files" | Out-Null
Start-Sleep -Seconds 1
Shot "06-home"

# Dock: Android folders tab (icon-only, content-desc "Android")
Tap-ByText "Android" | Out-Null
Start-Sleep -Seconds 1
Shot "07-android-folders"
Adb shell input swipe 540 1800 540 900 400 | Out-Null
Start-Sleep -Seconds 1
Shot "08-android-folders-scrolled"

# Tools tab
Tap-ByText "Tools" | Out-Null
Start-Sleep -Seconds 1
Shot "09-tools"
Tap-ByText "Device Care" | Out-Null
Start-Sleep -Seconds 2
Shot "10-device-care"
Adb shell input keyevent 4 | Out-Null
Start-Sleep -Milliseconds 800

# Settings tab -> Dock behaviour Capsule
Tap-ByText "Settings" | Out-Null
Start-Sleep -Seconds 1
Shot "11-settings"
# scroll settings down to appearance/dock behaviour area if needed
for ($i = 0; $i -lt 3; $i++) {
    if (Has-Text "Capsule") { break }
    Adb shell input swipe 540 1600 540 700 350 | Out-Null
    Start-Sleep -Milliseconds 700
}
Tap-ByText "Capsule" | Out-Null
Shot "12-settings-capsule"
# Back to Home via dock (settings is a tab root; dock visible at top of settings list? dock is overlay)
Tap-ByText "Home" | Out-Null
Start-Sleep -Seconds 1
# Scroll up on home to compress capsule dock
Adb shell input swipe 540 1800 540 700 350 | Out-Null
Start-Sleep -Milliseconds 400
Adb shell input swipe 540 1800 540 700 350 | Out-Null
Start-Sleep -Seconds 1
Shot "13-home-capsule-compressed"

# Drawer -> Shadow Vault via the Home header menu button
Tap-ByText "Home" | Out-Null
Start-Sleep -Seconds 1
Tap-ByText "Open navigation" | Out-Null
Start-Sleep -Seconds 1
if (-not (Has-Text "Shadow Vault")) {
    Adb shell input swipe 300 1800 300 900 350 | Out-Null
    Start-Sleep -Seconds 1
}
Tap-ByText "Shadow Vault" | Out-Null
Wait-Text "Shadow Vault" | Out-Null
Start-Sleep -Seconds 1
Shot "14-vault"

Write-Host "VERIFY DONE. Evidence in docs/evidence/"
& $Adb devices
