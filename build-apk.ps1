$ErrorActionPreference = 'Stop'
$root = $PSScriptRoot
$project = Join-Path $root 'android'
try {
    $sdkCandidates = @($env:ANDROID_HOME, $env:ANDROID_SDK_ROOT, "$env:LOCALAPPDATA\Android\Sdk")
    $sdk = $sdkCandidates | Where-Object { $_ -and (Test-Path (Join-Path $_ 'platforms\android-35\android.jar')) } | Select-Object -First 1
    if (-not $sdk) { throw 'Android SDK Platform 35 not found. In Android Studio > SDK Manager install Android 15 (API 35) and Android SDK Build-Tools.' }
    if (-not (Test-Path (Join-Path $sdk 'build-tools\34.0.0\apksigner.bat'))) { throw 'Install Android SDK Build-Tools 34.0.0 in Android Studio > SDK Manager > SDK Tools > Show Package Details.' }
    $env:ANDROID_HOME = $sdk
    $env:ANDROID_SDK_ROOT = $sdk
    $javaCandidates = @($env:JAVA_HOME, "$env:ProgramFiles\Android\Android Studio\jbr", "$env:LOCALAPPDATA\Programs\Android Studio\jbr")
    $jdk = $javaCandidates | Where-Object { $_ -and (Test-Path (Join-Path $_ 'bin\java.exe')) } | Select-Object -First 1
    if ($jdk) { $env:JAVA_HOME = $jdk; $env:Path = "$jdk\bin;$env:Path" }
    if (-not (Get-Command java.exe -ErrorAction SilentlyContinue)) { throw 'Java not found. Install JDK 17 or Android Studio and set JAVA_HOME.' }
    $cache = Join-Path $env:LOCALAPPDATA 'WingmanAI\build-tools'
    $gradle = Join-Path $cache 'gradle-8.9\bin\gradle.bat'
    if (-not (Test-Path $gradle)) {
        New-Item -ItemType Directory -Force -Path $cache | Out-Null
        $zip = Join-Path $cache 'gradle-8.9-bin.zip'
        Write-Host 'Downloading Gradle 8.9 from gradle.org...'
        $url = 'https://services.gradle.org/distributions/gradle-8.9-bin.zip'
        Invoke-WebRequest -UseBasicParsing -Uri $url -OutFile $zip
        $expected = (Invoke-WebRequest -UseBasicParsing -Uri "$url.sha256").Content.Trim()
        $actual = (Get-FileHash -Algorithm SHA256 -Path $zip).Hash
        if ($actual -ne $expected) { Remove-Item $zip -Force; throw 'Gradle download checksum mismatch.' }
        Expand-Archive -Path $zip -DestinationPath $cache -Force
    }
    Push-Location $project
    try {
        & $gradle ':app:assembleDebug' '--no-daemon'
        if ($LASTEXITCODE -ne 0) { throw "Gradle failed with exit code $LASTEXITCODE." }
    } finally { Pop-Location }
    $apk = Join-Path $project 'app\build\outputs\apk\debug\app-debug.apk'
    if (-not (Test-Path $apk)) { throw 'Gradle did not produce app-debug.apk.' }
    & (Join-Path $sdk 'build-tools\34.0.0\apksigner.bat') verify --verbose $apk
    if ($LASTEXITCODE -ne 0) { throw 'APK signature verification failed.' }
    $dest = Join-Path $root 'Wingman_AI_v0.1.1_debug.apk'
    Copy-Item -Path $apk -Destination $dest -Force
    Write-Host "APK created: $dest" -ForegroundColor Green
    Get-FileHash -Algorithm SHA256 -Path $dest | Format-List
    exit 0
} catch {
    Write-Host $_.Exception.Message -ForegroundColor Red
    exit 1
}
