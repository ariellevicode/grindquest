# Puts the grindquest watch app on a Galaxy Watch over Wi-Fi, from your PC.
#
#   irm https://raw.githubusercontent.com/ariellevicode/grindquest/main/tools/install-watch.ps1 | iex
param([string]$Apk)
$ErrorActionPreference = 'Stop'

if (-not $Apk) {
    $downloads = Join-Path $env:USERPROFILE 'Downloads'
    $Apk = Get-ChildItem $downloads -Filter 'grindquest-watch*.apk' -ErrorAction SilentlyContinue |
        Sort-Object LastWriteTime -Descending | Select-Object -First 1 -ExpandProperty FullName
}
while (-not $Apk -or -not (Test-Path $Apk)) {
    $Apk = (Read-Host 'Drag grindquest-watch.apk into this window and press Enter').Trim().Trim('"')
}
Write-Host "Installing $Apk"

$adb = (Get-Command adb -ErrorAction SilentlyContinue).Source
$tools = Join-Path $env:LOCALAPPDATA 'grindquest-tools'
if (-not $adb) { $adb = Join-Path $tools 'platform-tools\adb.exe' }
if (-not (Test-Path $adb)) {
    Write-Host ''
    Write-Host 'This needs adb, a small tool by Google. Its terms: https://developer.android.com/studio/terms'
    if ((Read-Host 'Download it from Google now? (y/n)') -ne 'y') { return }
    New-Item -ItemType Directory -Force $tools | Out-Null
    $zip = Join-Path $tools 'platform-tools.zip'
    Invoke-WebRequest 'https://dl.google.com/android/repository/platform-tools-latest-windows.zip' -OutFile $zip -UseBasicParsing
    Expand-Archive $zip $tools -Force
    Remove-Item $zip
}

Write-Host ''
Write-Host 'On the watch, on the same Wi-Fi as this PC:'
Write-Host '  1. Settings, About watch, Software information: tap Software version 7 times.'
Write-Host '  2. Settings, Developer options: turn on ADB debugging, then Wireless debugging.'
Write-Host '  3. In Wireless debugging, tap Pair new device. It shows a code and an address.'
Write-Host ''
$pair = (Read-Host 'Address on the Pair screen, like 192.168.1.20:37123').Trim()
$code = (Read-Host 'The 6 digit code').Trim()
& $adb pair $pair $code
if ($LASTEXITCODE -ne 0) { throw 'Pairing did not work. Check the address and the code, then run this again.' }
Write-Host ''
Write-Host 'Go back one screen on the watch. The address there has another number at the end.'
$address = (Read-Host 'Address on the Wireless debugging screen').Trim()
& $adb connect $address
& $adb -s $address install -r $Apk
if ($LASTEXITCODE -ne 0) { throw 'The install did not work. The lines above say why.' }
& $adb disconnect $address | Out-Null
Write-Host ''
Write-Host 'Done. grindquest is in the app list of the watch. You can turn Wireless debugging off again.'
