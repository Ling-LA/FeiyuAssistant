param([int]$Version,[switch]$WithoutFishVoice,[switch]$Unsigned)
$ErrorActionPreference='Stop'
$base=$PSScriptRoot
[xml]$manifest=Get-Content -Raw -LiteralPath (Join-Path $base 'AndroidManifest.xml') -Encoding utf8
$ns='http://schemas.android.com/apk/res/android'
$versionName=$manifest.DocumentElement.GetAttribute('versionName',$ns)
if($versionName -cnotmatch '^\d+\.\d+(\.\d+)?$'){throw "Use a numeric Android versionName"}
if(!$PSBoundParameters.ContainsKey('Version')){$Version=[int]$manifest.DocumentElement.GetAttribute('versionCode',$ns)}
if($Version -lt 1){throw 'Invalid versionCode'}
$flavor=if($WithoutFishVoice){"generic"}else{"default"}
$stage=Join-Path $base "..\stage\v$Version-$flavor"
$lib=Join-Path $base '..\libs'
$sdk=if($env:ANDROID_HOME){$env:ANDROID_HOME}elseif($env:ANDROID_SDK_ROOT){$env:ANDROID_SDK_ROOT}else{'C:\Android\Sdk'}
$tools=Join-Path $sdk 'build-tools\36.0.0'
$android=Join-Path $sdk 'platforms\android-36\android.jar'
$env:JAVA_HOME = Split-Path (Split-Path (Get-Command javac.exe).Source)
function Assert-Success {if ($LASTEXITCODE -ne 0) {throw "Build step failed: $LASTEXITCODE"}}
New-Item -ItemType Directory -Path $stage,"$stage\obj" -Force | Out-Null
Push-Location $base
try {
 & "$tools\aapt2.exe" compile --dir res -o "$stage\res.zip"; Assert-Success
 & "$tools\aapt2.exe" link -I $android --manifest AndroidManifest.xml --version-code $Version --replace-version -o "$stage\unsigned.apk" "$stage\res.zip"; Assert-Success
 $sources=@(Get-ChildItem src -Filter *.java -Recurse | ForEach-Object FullName)
 $generated=Join-Path $stage "AppVersion.java"
 Set-Content -LiteralPath $generated -Encoding utf8NoBOM -Value ('package io.github.ling.echocheck; final class AppVersion { static final String NAME="'+$versionName+'"; }')
 $sources+=$generated
 & javac.exe --release 11 -encoding UTF-8 -cp "$android;$lib\*;voice-lib\*" -d "$stage\obj" @sources; Assert-Success
 & jar.exe cf "$stage\code.jar" -C "$stage\obj" .; Assert-Success
 $deps=@(Get-ChildItem $lib,voice-lib -Filter *.jar | ForEach-Object FullName)
 & "$tools\d8.bat" --release --min-api 30 --lib $android --output "$stage" "$stage\code.jar" @deps; Assert-Success
 $personal=@('assets/fish/ref.pcm','assets/fish/wake.pcm')
 $assets=@('assets/asr/model.int8.onnx','assets/asr/tokens.txt','assets/fish/voice.zip',
    'assets/kw/decoder.onnx','assets/kw/encoder.onnx','assets/kw/joiner.onnx','assets/kw/tokens.txt','assets/kw/words.txt',
    'assets/sense/model.int8.onnx','assets/sense/tokens.txt','assets/tessdata/chi_sim.traineddata','assets/tessdata/eng.traineddata',
    'assets/feiyu-layout.pptx','assets/feiyu-plugin.mjs','assets/scene-labels.txt','assets/scene.tflite')
 if(!$WithoutFishVoice){$assets+=$personal}
 foreach($entry in $assets){if(!(Test-Path -LiteralPath $entry -PathType Leaf)){throw "Missing $entry. Run python prepare.py from the repository root."}}
 & jar.exe u0f "$stage\unsigned.apk" -C $stage classes.dex -C native lib @assets; Assert-Success
 $entries=& jar.exe tf "$stage\unsigned.apk"; Assert-Success
 foreach($entry in $assets){if($entries -cnotcontains $entry){throw "Not packaged: $entry"}}
 if($WithoutFishVoice -and ($entries -match '(?i)\.(pcm|wav|mp3|flac|ogg|m4a)$')){throw 'Unexpected audio in generic APK'}
 Write-Output "Build variant $flavor. Voice samples: $(@($entries -match '\.pcm$').Count)"
 & "$tools\zipalign.exe" -f -P 16 4 "$stage\unsigned.apk" "$stage\aligned.apk"; Assert-Success
 if($Unsigned){return}
 $key=Join-Path $base '..\stage\test.jks'
 if (-not(Test-Path $key)) { & keytool.exe -genkeypair -alias probe -keystore $key -storepass android -keypass android -dname 'CN=Local Echo Check Test' -validity 730 -keyalg RSA -keysize 2048; Assert-Success }
 & "$tools\apksigner.bat" sign --ks $key --ks-pass pass:android --out "$stage\EchoCheck.apk" "$stage\aligned.apk"; Assert-Success
 & "$tools\apksigner.bat" verify --verbose "$stage\EchoCheck.apk"; Assert-Success
} finally { Pop-Location }
