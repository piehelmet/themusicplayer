# Creates the release signing key for The Music Player.
#
# Run once:  powershell -ExecutionPolicy Bypass -File .\make-keystore.ps1
#
# The keystore and its passwords are written next to this script but are
# git-ignored. BACK THEM UP SOMEWHERE SAFE: if this key is lost you can never
# publish an update to the same app identity again.
#
# Optional overrides:
#   -Keystore  path       (default: .\release.jks)
#   -Alias     name       (default: themusicplayer)
#   -Force                overwrite an existing keystore

param(
    [string]$Keystore = (Join-Path $PSScriptRoot 'release.jks'),
    [string]$Alias    = 'themusicplayer',
    [switch]$Force
)

$ErrorActionPreference = 'Stop'

if ((Test-Path $Keystore) -and -not $Force) {
    throw "Keystore already exists at $Keystore. Use -Force to replace it (this breaks app updates)."
}

# Find keytool via JAVA_HOME, else PATH.
$keytool = if ($env:JAVA_HOME) { Join-Path $env:JAVA_HOME 'bin\keytool.exe' } else { $null }
if (-not $keytool -or -not (Test-Path $keytool)) {
    $cmd = Get-Command keytool.exe -ErrorAction SilentlyContinue
    if (-not $cmd) { throw 'keytool.exe not found; set JAVA_HOME.' }
    $keytool = $cmd.Source
}

# Random 24-character password from a URL-safe alphabet.
$alphabet = 'ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789'
$rng = [System.Security.Cryptography.RandomNumberGenerator]::Create()
$buf = New-Object byte[] 24
$rng.GetBytes($buf)
$password = -join ($buf | ForEach-Object { $alphabet[$_ % $alphabet.Length] })

& $keytool -genkeypair -v `
    -keystore $Keystore `
    -storetype PKCS12 `
    -alias $Alias `
    -storepass $password -keypass $password `
    -dname 'CN=The Music Player, O=JDK, C=US' `
    -keyalg RSA -keysize 4096 -validity 10950
if ($LASTEXITCODE) { throw 'keytool failed' }

$props = @(
    "storeFile=$(Split-Path -Leaf $Keystore)"
    "storePassword=$password"
    "keyAlias=$Alias"
    "keyPassword=$password"
) -join "`n"
Set-Content -Path (Join-Path $PSScriptRoot 'keystore.properties') -Value $props -Encoding ASCII

Write-Host ''
Write-Host "Keystore:  $Keystore"
Write-Host "Props:     $(Join-Path $PSScriptRoot 'keystore.properties')"
Write-Host ''
Write-Host 'BACK UP BOTH FILES NOW (release.jks and keystore.properties).' -ForegroundColor Yellow
Write-Host 'They are git-ignored on purpose. Losing them means you cannot update the app.' -ForegroundColor Yellow
