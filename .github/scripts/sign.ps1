param(
    [Parameter(Mandatory)][int]$Code,
    [Parameter(Mandatory)][string]$VersionName
)
$ErrorActionPreference = "Stop"
$tools = Join-Path $env:ANDROID_HOME 'build-tools\36.0.0'
$signer = Join-Path $tools 'apksigner.bat'
$apk = Join-Path $PWD 'stage\publish\FeiyuAssistant-arm64-v8a.apk'
$inputApk = Join-Path $PWD "stage\v$Code-default\aligned.apk"
$expected = (Get-Content -Raw "$PSScriptRoot\release-cert.sha256").Trim()
if ($expected -notmatch '^[A-Fa-f0-9]{64}$') {throw "Missing pinned release certificate"}
if (!$env:FEIYU_RELEASE_STORE_B64 -or !$env:FEIYU_RELEASE_PASSWORD) {throw "No production signing key"}
New-Item -ItemType Directory -Force -Path (Split-Path $apk) | Out-Null
$key = Join-Path $env:RUNNER_TEMP ("feiyu-" + [guid]::NewGuid().ToString('N') + ".p12")
try {
    [IO.File]::WriteAllBytes($key, [Convert]::FromBase64String($env:FEIYU_RELEASE_STORE_B64))
    $env:FEIYU_RELEASE_STORE_B64 = $null
    $env:FEIYU_RELEASE_PASSWORD = $env:FEIYU_RELEASE_PASSWORD.Trim()
    & $signer sign --ks $key --ks-type PKCS12 --ks-key-alias feiyu --ks-pass env:FEIYU_RELEASE_PASSWORD --key-pass env:FEIYU_RELEASE_PASSWORD --out $apk $inputApk
    if ($LASTEXITCODE) {throw "APK signing failed"}
} finally {
    $env:FEIYU_RELEASE_PASSWORD = $null
    $env:FEIYU_RELEASE_STORE_B64 = $null
    if (Test-Path -LiteralPath $key) {Remove-Item -LiteralPath $key -Force}
}
$report = & $signer verify --verbose --print-certs $apk
if ($LASTEXITCODE -ne 0 -or !($report -match "^Signer #1 certificate SHA-256 digest: $expected$")) {throw "APK signature or signer mismatch"}
$badging = & "$tools\aapt2.exe" dump badging $apk
$identity = "package: name='io.github.ling.echocheck' versionCode='$Code' versionName='$VersionName'"
if ($LASTEXITCODE -ne 0 -or !$badging[0].StartsWith($identity) -or !($badging -match "^native-code: 'arm64-v8a'")) {throw "APK identity mismatch"}
Write-Host "Verified $identity"
Write-Host "Certificate SHA-256 $expected"
