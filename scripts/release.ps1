<#
.SYNOPSIS
  Build a signed release APK and publish it as a GitHub release.
.EXAMPLE
  .\scripts\release.ps1 -Version 0.1.0
#>
param(
    [Parameter(Mandatory = $true)]
    [ValidatePattern('^\d+\.\d+\.\d+$')]
    [string]$Version,

    # Build and copy the APK but skip `gh release create`.
    [switch]$SkipPublish
)

$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
Set-Location $root

$keystoreProps = Join-Path $env:USERPROFILE '.routines\keystore.properties'
if (-not $SkipPublish -and -not (Test-Path $keystoreProps)) {
    throw "Signing key missing: $keystoreProps not found. Create the release keystore and keystore.properties first; refusing to publish a debug-signed APK."
}

if (-not $env:JAVA_HOME) {
    $env:JAVA_HOME = 'C:\Program Files\Android\Android Studio\jbr'
}

$major, $minor, $patch = $Version.Split('.') | ForEach-Object { [int]$_ }
$versionCode = $major * 10000 + $minor * 100 + $patch

& .\gradlew.bat assembleRelease "-PversionName=$Version" "-PversionCode=$versionCode"
if ($LASTEXITCODE -ne 0) { throw "assembleRelease failed" }

$built = Join-Path $root 'app\build\outputs\apk\release'
$source = Get-ChildItem $built -Filter '*.apk' | Select-Object -First 1
if (-not $source) { throw "No APK found in $built" }

$apk = Join-Path $root "routines-v$Version.apk"
Copy-Item $source.FullName $apk -Force
Write-Host "Built $apk (versionCode $versionCode)"

if ($SkipPublish) { return }

gh release create "v$Version" $apk --title "Routines v$Version" --generate-notes
if ($LASTEXITCODE -ne 0) { throw "gh release create failed" }
