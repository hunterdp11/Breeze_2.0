# Run after :app:assembleRelease, before distributing a direct-download build.
param(
    [string]$Apk = "$PSScriptRoot/app/build/outputs/apk/release/app-arm64-v8a-release.apk",
    [string]$Sdk = $(if ($env:ANDROID_HOME) { $env:ANDROID_HOME } else { "$env:LOCALAPPDATA/Android/Sdk" })
)
$ErrorActionPreference = 'Stop'
$toolsDir = Join-Path $Sdk 'build-tools/35.0.0'
$signature = & "$toolsDir/apksigner.bat" verify --verbose --print-certs $Apk
if ($LASTEXITCODE -ne 0) { throw 'APK signature verification failed.' }
foreach ($scheme in 2,3) {
    if (!($signature -match "^Verified using v$scheme .*: true$")) { throw "Missing v$scheme signature." }
}
$certs = @($signature -match '^Signer #\d+ certificate SHA-256 digest:')
$source = Get-Content "$PSScriptRoot/app/src/main/java/com/dpx/breeze/ReleaseSigner.kt" -Raw
if ($certs.Count -ne 1 -or $source -notmatch 'RELEASE_CERT = "([^"]+)"') {
    throw 'Expected a single release certificate and a signing pin.'
}
$pin = [BitConverter]::ToString([Convert]::FromBase64String($Matches[1])).Replace('-', '')
if (($certs[0] -split ': ')[-1] -ne $pin) { throw 'Signer mismatch. This APK will not open.' }
$policy = Get-Content "$PSScriptRoot/app/src/main/java/com/dpx/breeze/data/OfficialUpdates.kt" -Raw
if ($policy -notmatch 'OTA_CERT = "([^"]+)"') { throw 'Missing official update signing pin.' }
$otaPin = [BitConverter]::ToString([Convert]::FromBase64String($Matches[1])).Replace('-', '')
if ($pin -ne $otaPin) { throw 'This build is ineligible for official Breeze updates. Check the signing identity.' }
$manifest = & "$toolsDir/aapt.exe" dump badging $Apk
if ($LASTEXITCODE -ne 0 -or ($manifest -match '^application-debuggable') -or
    !($manifest -match "^package: name='com\.dpx\.breeze'")) { throw 'Unexpected release manifest.' }

$config = Get-Content "$PSScriptRoot/app/build.gradle.kts" -Raw
if ($config -notmatch 'versionName\s*=\s*"(\d+\.\d+\.\d+)"') { throw 'Expected a three-part release version.' }
$version = $Matches[1]
if ($config -notmatch 'versionCode\s*=\s*(\d+)') { throw 'Missing Android version code.' }
$versionCode = $Matches[1]
$package = $manifest -match '^package:' | Select-Object -First 1
if (!$package.Contains("versionName='$version'") -or !$package.Contains("versionCode='$versionCode'")) {
    throw 'APK version differs from app/build.gradle.kts. Rebuild before tagging.'
}
$size = (Get-Item -LiteralPath $Apk).Length
if ($size -lt 256000 -or $size -gt 268435456) { throw 'APK size outside the updater limits.' }

Add-Type -AssemblyName System.IO.Compression.FileSystem
$zip = [IO.Compression.ZipFile]::OpenRead((Resolve-Path $Apk).Path)
try {
    $dex = @($zip.Entries | Where-Object { $_.FullName -match '^classes\d*\.dex$' })
    if (!$dex.Count) { throw 'Missing DEX code.' }
    foreach ($entry in $zip.Entries) {
        if ($entry.FullName -match '(?i)(mapping\.txt|keystore\.properties|\.(jks|keystore|kt|java|pem|p12))$') {
            throw "Private build material in APK: $($entry.FullName)"
        }
    }
    foreach ($entry in $dex) {
        $reader = [IO.StreamReader]::new($entry.Open(), [Text.Encoding]::ASCII)
        try { $code = $reader.ReadToEnd() } finally { $reader.Dispose() }
        foreach ($marker in 'YouTubeRepository','HomeDiscovery','PlaylistMixer','InnerTubeClient',
            'Canonical fallback for ', 'All stream tiers failed for ', 'NewPipeExtractor initialized with') {
            if ($code.Contains($marker)) { throw "Release detail still visible: $marker" }
        }
    }
} finally { $zip.Dispose() }
Write-Output 'Release signature, signing pin, manifest and DEX spot checks passed.'
Write-Output "GitHub tag v$version (Android code $versionCode). Attach as Breeze-arm64-v8a.apk."
Get-FileHash $Apk -Algorithm SHA256
