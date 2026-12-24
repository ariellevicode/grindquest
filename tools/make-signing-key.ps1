# Makes the key that signs the phone and watch apps, on your own PC, and helps you store it on GitHub.
# With it, a new version installs over the old one and keeps your data. Run it once.
#
#   irm https://raw.githubusercontent.com/ariellevicode/grindquest/main/tools/make-signing-key.ps1 | iex
param(
    [string]$Folder = (Join-Path ([Environment]::GetFolderPath('MyDocuments')) 'grindquest-key'),
    [switch]$NoCopy
)
$ErrorActionPreference = 'Stop'
$file = Join-Path $Folder 'grindquest.pfx'
$note = Join-Path $Folder 'password.txt'

if (Test-Path $file) {
    Write-Host "Using the key that is already in $Folder"
    $password = (Get-Content $note -Raw).Trim()
} else {
    New-Item -ItemType Directory -Force $Folder | Out-Null
    $bytes = New-Object byte[] 24
    $random = [Security.Cryptography.RandomNumberGenerator]::Create()
    $random.GetBytes($bytes)
    $password = -join ($bytes | ForEach-Object { $_.ToString('x2') })
    $cert = New-SelfSignedCertificate -Type Custom -Subject 'CN=grindquest' -KeyAlgorithm RSA -KeyLength 3072 `
        -HashAlgorithm SHA256 -KeyExportPolicy Exportable -NotAfter (Get-Date).AddYears(40) -CertStoreLocation 'Cert:\CurrentUser\My'
    try {
        $secure = ConvertTo-SecureString $password -AsPlainText -Force
        Export-PfxCertificate -Cert $cert -FilePath $file -Password $secure | Out-Null
    } finally {
        Remove-Item "Cert:\CurrentUser\My\$($cert.Thumbprint)" -DeleteKey
    }
    Set-Content -Path $note -Value $password -Encoding ascii
    Write-Host "Made a new key in $Folder"
    Write-Host 'Keep a copy of that folder somewhere safe and never share it.'
}
if ($NoCopy) { return }

$page = 'https://github.com/ariellevicode/grindquest/settings/secrets/actions/new'
Write-Host ''
Write-Host '1 of 2. A GitHub page opens now. Name:  SIGNING_KEY'
Write-Host '        Click in the Secret box, press Ctrl+V, then Add secret.'
Set-Clipboard ([Convert]::ToBase64String([IO.File]::ReadAllBytes($file)))
Start-Process $page
Read-Host 'Press Enter here when that is saved'
Write-Host ''
Write-Host '2 of 2. The same page opens again. Name:  SIGNING_PASSWORD'
Write-Host '        Click in the Secret box, press Ctrl+V, then Add secret.'
Set-Clipboard $password
Start-Process $page
Read-Host 'Press Enter here when that is saved'
Set-Clipboard ' '
Write-Host 'Done. Now make a build that uses it: press Run workflow on the page that opens, then the green Run workflow button.'
Write-Host 'Install the files of that new build, not of an older one.'
Start-Process 'https://github.com/ariellevicode/grindquest/actions/workflows/build.yml'
