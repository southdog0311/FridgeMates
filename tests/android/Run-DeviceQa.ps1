param(
    [string]$Serial,
    [switch]$Offline,
    [string]$JavaHome = $env:JAVA_HOME,
    [string]$SdkRoot = $env:ANDROID_HOME
)
$ErrorActionPreference = 'Stop'
$workspace = (Resolve-Path (Join-Path $PSScriptRoot '../..')).Path
if (-not $JavaHome) {
    $jdk = Get-ChildItem (Join-Path $workspace '.labfridge-tools/jdk') -Directory -ErrorAction SilentlyContinue | Select-Object -First 1
    if ($jdk) { $JavaHome = $jdk.FullName }
}
if (-not $SdkRoot) { $SdkRoot = Join-Path $env:LOCALAPPDATA 'Android/Sdk' }
if ($JavaHome) {
    $env:JAVA_HOME = $JavaHome
    $env:PATH = "$(Join-Path $JavaHome 'bin');$env:PATH"
}
$adb = Join-Path $SdkRoot 'platform-tools/adb.exe'
if (-not (Test-Path -LiteralPath $adb)) { throw 'Android SDK platform-tools were not found.' }
$env:PATH = "$(Split-Path $adb);$env:PATH"
if ($Serial) { $env:ANDROID_SERIAL = $Serial }
$cli = Join-Path $workspace 'tests/firestore/node_modules/firebase-tools/lib/bin/firebase.js'
if (-not (Test-Path -LiteralPath $cli)) { throw 'Install the dependencies in tests/firestore first.' }

function Invoke-Checked([string]$Executable, [string[]]$Arguments) {
    & $Executable @Arguments
    if ($LASTEXITCODE -ne 0) { throw "$Executable exited with code $LASTEXITCODE." }
}

Push-Location -LiteralPath $workspace
$reversedPorts = @()
try {
    Invoke-Checked $adb @('get-state')
    $gradleTasks = @(':app:assembleDebug', ':app:assembleDebugAndroidTest', ':app:testDebugUnitTest', ':app:lintDebug')
    if ($Offline) { $gradleTasks = @('--offline') + $gradleTasks }
    Invoke-Checked '.\gradlew.bat' $gradleTasks
    Invoke-Checked $adb @('install', '-r', 'app/build/outputs/apk/debug/app-debug.apk')
    Invoke-Checked $adb @('install', '-r', 'app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk')
    foreach ($port in 8089, 9099) {
        if ((& $adb reverse --list) -match "tcp:$port\s") {
            throw "A reverse mapping for port $port already exists. Remove it before starting the test."
        }
        Invoke-Checked $adb @('reverse', "tcp:$port", "tcp:$port")
        $reversedPorts += $port
    }
    $runner = "node tests/android/run-instrumentation.cjs"
    Invoke-Checked 'node' @($cli, 'emulators:exec', '--config', 'firebase.json', '--project', 'demo-fridgemates', '--only', 'auth,firestore', $runner)
} finally {
    foreach ($port in $reversedPorts) { & $adb reverse --remove "tcp:$port" }
    Pop-Location
}




