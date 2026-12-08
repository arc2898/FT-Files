# Reproduce office/gallery behaviour on emulator with real generated files.
$ErrorActionPreference = "Continue"
$ProjectRoot = Split-Path -Parent $PSScriptRoot
$Adb = "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe"
$Serial = "emulator-5554"
$Evidence = Join-Path $ProjectRoot "docs\evidence"
$Tmp = Join-Path $env:TEMP "ftfiles-office"
New-Item -ItemType Directory -Force $Tmp | Out-Null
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
function Wait-Text($text, $timeoutSec = 30) {
    $deadline = (Get-Date).AddSeconds($timeoutSec)
    while ((Get-Date) -lt $deadline) {
        if (Has-Text $text) { return $true }
        Start-Sleep -Milliseconds 800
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
                $y = [int](([int]$Matches[2] + [int]$Matches[3]) / 2)
                # NOTE: y uses group 2..4 correctly below (recompute)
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

# Seed real office + image files
Adb shell mkdir -p /sdcard/Download /sdcard/Pictures | Out-Null
Adb push "$env:TEMP\ft-office\sample.docx" /sdcard/Download/sample.docx | Out-Null
Adb push "$env:TEMP\ft-office\sample.xlsx" /sdcard/Download/sample.xlsx | Out-Null
Adb push (Join-Path $Evidence "16-launcher-icon.png") /sdcard/Pictures/aaa-first.png | Out-Null
Adb push (Join-Path $Evidence "06-home.png") /sdcard/Pictures/bbb-second.png | Out-Null

function Scroll-Until($text) {
    for ($i = 0; $i -lt 8; $i++) {
        if (Has-Text $text) { return }
        Adb shell input swipe 540 1800 540 900 350 | Out-Null
        Start-Sleep -Milliseconds 700
    }
}

Adb shell am start -n com.ftfiles.app/.MainActivity | Out-Null
Wait-Text "Storage & Files" | Out-Null
Tap-ByText "Android" | Out-Null
Wait-Text "Android folders" | Out-Null
Scroll-Until "Download"
Tap-ByText "Download" | Out-Null
Wait-Text "sample.docx" | Out-Null
Shot "18-office-explorer-download"
Tap-ByText "sample.docx" | Out-Null
Start-Sleep -Seconds 2
Shot "19-office-docx"
Adb shell input keyevent 4 | Out-Null
Start-Sleep -Seconds 1
Tap-ByText "sample.xlsx" | Out-Null
Start-Sleep -Seconds 2
Shot "20-office-xlsx"
Adb shell input keyevent 4 | Out-Null
Start-Sleep -Seconds 1
# Back to folders root via back stack pops
for ($i = 0; $i -lt 2; $i++) { Adb shell input keyevent 4 | Out-Null; Start-Sleep -Milliseconds 700 }
Tap-ByText "Android" | Out-Null
Wait-Text "Android folders" | Out-Null
Scroll-Until "Pictures"
Tap-ByText "Pictures" | Out-Null
Wait-Text "aaa-first.png" | Out-Null
Tap-ByText "aaa-first.png" | Out-Null
Start-Sleep -Seconds 2
Shot "21-gallery-first"
Adb shell input swipe 800 1200 250 1200 350 | Out-Null
Start-Sleep -Seconds 1
Shot "22-gallery-after-swipe"
Write-Host "OFFICE VERIFY DONE"
