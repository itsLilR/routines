# Creates the release signing key for Routines. Run it yourself; it asks for the password
# and never prints it. Output: %USERPROFILE%\.routines\release.jks + keystore.properties.
# BACK UP that folder: losing it means future versions can't update the installed app.
$ErrorActionPreference = 'Stop'
$dir = Join-Path $env:USERPROFILE '.routines'
$jks = Join-Path $dir 'release.jks'
$props = Join-Path $dir 'keystore.properties'
if (Test-Path $jks) { throw "A key already exists at $jks; refusing to overwrite it." }
New-Item -ItemType Directory -Force $dir | Out-Null

$p1 = Read-Host 'Choose a key password (min 6 chars)' -AsSecureString
$p2 = Read-Host 'Type it again' -AsSecureString
$plain1 = [Runtime.InteropServices.Marshal]::PtrToStringBSTR([Runtime.InteropServices.Marshal]::SecureStringToBSTR($p1))
$plain2 = [Runtime.InteropServices.Marshal]::PtrToStringBSTR([Runtime.InteropServices.Marshal]::SecureStringToBSTR($p2))
if ($plain1 -ne $plain2) { throw 'Passwords did not match.' }
if ($plain1.Length -lt 6) { throw 'Password must be at least 6 characters.' }

$keytool = 'C:\Program Files\Android\Android Studio\jbr\bin\keytool.exe'
& $keytool -genkeypair -v -keystore $jks -alias routines -keyalg RSA -keysize 4096 -validity 36500 `
    -storepass $plain1 -keypass $plain1 -dname 'CN=Routines, O=lilrajoo' | Out-Null
if ($LASTEXITCODE -ne 0) { throw 'keytool failed.' }

@"
storeFile=$($jks -replace '\\','/')
storePassword=$plain1
keyAlias=routines
keyPassword=$plain1
"@ | Set-Content -Encoding ascii $props
$plain1 = $null; $plain2 = $null
Write-Host "Key created in $dir. Back up this folder somewhere safe (e.g. a USB stick or password manager)."
