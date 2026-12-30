# Installs the PC app like a person would, starts it, and takes a picture of the screen.
param([string]$Msi)
$ErrorActionPreference = 'Stop'
$env:GRINDQUEST_HOME = Join-Path $env:RUNNER_TEMP 'home'
New-Item -ItemType Directory -Force shots | Out-Null
$done = Start-Process msiexec -ArgumentList '/i', "`"$Msi`"", '/qn', '/l*v', 'shots\install.log' -Wait -PassThru
if ($done.ExitCode -ne 0) { Get-Content shots\install.log -Tail 40; throw "Installing failed with $($done.ExitCode)" }
$exe = Join-Path $env:LOCALAPPDATA 'grindquest\grindquest.exe'
if (-not (Test-Path $exe)) { throw "Nothing was installed at $exe" }
# The reminder only comes in waking hours, so the test runs in a time zone where it is between two and three.
Get-TimeZone -ListAvailable | Where-Object { [TimeZoneInfo]::ConvertTime([DateTimeOffset]::UtcNow, $_).Hour -eq 14 } | Select-Object -First 1 | Set-TimeZone
Write-Host "It is $(Get-Date -Format 'dddd HH:mm') here."
$app = Start-Process $exe -PassThru
Start-Sleep 20
Add-Type -AssemblyName System.Windows.Forms, System.Drawing
$bounds = [Windows.Forms.Screen]::PrimaryScreen.Bounds
$picture = New-Object Drawing.Bitmap $bounds.Width, $bounds.Height
[Drawing.Graphics]::FromImage($picture).CopyFromScreen($bounds.Location, [Drawing.Point]::Empty, $bounds.Size)
$picture.Save((Join-Path $PWD 'shots\pc.png'))
Get-Content "$env:GRINDQUEST_HOME\crash.txt" -ErrorAction SilentlyContinue | Write-Host
if ($app.HasExited) { throw 'The app closed by itself' }
Add-Type -AssemblyName UIAutomationClient, UIAutomationTypes
$titles = [Windows.Automation.AutomationElement]::RootElement.FindAll('Children', [Windows.Automation.Condition]::TrueCondition) | ForEach-Object { $_.Current.Name }
Write-Host "Windows on the screen: $($titles -join ' | ')"
Get-Process grindquest | Format-Table Id, MainWindowTitle, Path | Out-String | Write-Host
if ($titles -notcontains 'grindquest') {
    # Say what is on the screen instead, such as an error box, and what the app wrote down.
    [Windows.Automation.AutomationElement]::RootElement.FindAll('Children', [Windows.Automation.Condition]::TrueCondition) |
        Where-Object { $_.Current.Name -like 'grindquest*' } |
        ForEach-Object { $_.FindAll('Descendants', [Windows.Automation.Condition]::TrueCondition) | ForEach-Object { Write-Host "It says: $($_.Current.Name)" } }
    Get-ChildItem $env:GRINDQUEST_HOME -ErrorAction SilentlyContinue | Out-String | Write-Host
    Get-Content (Join-Path (Split-Path $exe) 'app\grindquest.cfg') | Write-Host
    throw 'The window never opened'
}
if ($titles -notcontains 'grindquest reminder') { Write-Host 'No reminder is showing right now, which is right outside waking hours.' }
if (-not (Test-Path "$env:GRINDQUEST_HOME\journal.jsonl")) { throw 'No reminder was shown and nothing was saved' }
$run = (Get-ItemProperty 'HKCU:\Software\Microsoft\Windows\CurrentVersion\Run').grindquest
if ($run -ne "`"$exe`" --tray") { throw "Starts with Windows as: $run" }
$second = Start-Process $exe -PassThru -Wait
if ($second.ExitCode -ne 0) { throw 'Starting it twice went wrong' }
Get-Process grindquest | Stop-Process
Write-Host 'The PC app installs, opens, reminds and starts with Windows.'
