param(
    [string]$AndroidSdk = "C:\Users\lselisi\AndroidSdk",
    [string]$Jdk = "$env:USERPROFILE\.jdks",
    [string]$BuildTools = "36.0.0",
    [string]$Platform = "android-36",
    [string]$Keystore = "",
    [string]$KeystoreAlias = "androiddebugkey",
    [string]$KeystorePass = "android"
)

# Lightweight, deterministic APK build: aapt2 -> javac -> d8 -> zipalign -> apksigner.
# No Gradle/Android Studio project is required. Output: dist/DYQuiet-<version>.apk
$ErrorActionPreference = "Stop"
$root = Split-Path $PSScriptRoot -Parent
$app = Join-Path $root "app\src\main"
$build = Join-Path $root ".build"
$dist = Join-Path $root "dist"
$tools = Join-Path $AndroidSdk "build-tools\$BuildTools"
$androidJar = Join-Path $AndroidSdk "platforms\$Platform\android.jar"
$apiJar = Join-Path $root "libs\libxposed-api-102.0.0.jar"
$java = Join-Path $Jdk "bin\java.exe"
$javac = Join-Path $Jdk "bin\javac.exe"
$jarTool = Join-Path $Jdk "bin\jar.exe"
$env:JAVA_HOME = $Jdk
$env:Path = "$Jdk\bin;$env:Path"
# aapt2's Windows build rejects non-ASCII absolute paths; run it from the project
# root with relative source/output paths instead.
Push-Location $root

foreach ($required in @($androidJar, $apiJar, $java, $javac, $jarTool, (Join-Path $tools "aapt2.exe"),
                           (Join-Path $tools "zipalign.exe"), (Join-Path $tools "d8.bat"))) {
    if (-not (Test-Path -LiteralPath $required)) { throw "Missing build dependency: $required" }
}

function Invoke-Tool([string]$exe, [string[]]$arguments) {
    & $exe @arguments
    if ($LASTEXITCODE -ne 0) { throw "$([IO.Path]::GetFileName($exe)) exited with code $LASTEXITCODE" }
}

# The manifest is the single source of truth for the version.
$manifestText = Get-Content -LiteralPath (Join-Path $app "AndroidManifest.xml") -Raw -Encoding UTF8
$versionName = [regex]::Match($manifestText, 'android:versionName="([^"]+)"').Groups[1].Value
$versionCode = [regex]::Match($manifestText, 'android:versionCode="([^"]+)"').Groups[1].Value
if (-not $versionName -or -not $versionCode) { throw "Manifest version is missing" }

if (Test-Path -LiteralPath $build) { Remove-Item -LiteralPath $build -Recurse -Force }
New-Item -ItemType Directory -Force -Path $build, (Join-Path $build "gen"), (Join-Path $build "classes"),
    (Join-Path $build "dex"), $dist | Out-Null

$resZip = ".build\res.zip"
$resApk = Join-Path $build "resources.apk"
Write-Host "[1/6] aapt2: compile resources"
Invoke-Tool (Join-Path $tools "aapt2.exe") @("compile", "--dir", "app\src\main\res", "-o", $resZip)
Write-Host "[2/6] aapt2: link manifest and resources"
Invoke-Tool (Join-Path $tools "aapt2.exe") @("link", "-I", $androidJar, "--manifest", "app\src\main\AndroidManifest.xml",
    "--java", ".build\gen", "-o", ".build\resources.apk", "--auto-add-overlay", "-R", $resZip)

Write-Host "[3/6] javac: compile module"
# API 102 classes refer to AndroidX / libxposed annotations that are not needed by
# javac for normal compilation once their declarations are on the classpath. These
# tiny stubs are compile-time only and are deliberately not packaged into the APK.
$stubOut = ".build\compile-stubs"
New-Item -ItemType Directory -Force -Path $stubOut | Out-Null
$stubSources = @(Get-ChildItem -Path "compile-stubs" -Recurse -Filter "*.java" |
    ForEach-Object { Resolve-Path -Relative -LiteralPath $_.FullName })
$stubArgs = @("-encoding", "UTF-8", "-source", "8", "-target", "8", "-Xlint:-options",
    "-d", $stubOut) + $stubSources
Invoke-Tool $javac $stubArgs
$sources = @(Get-ChildItem -Path "app\src\main\java", ".build\gen" -Recurse -Filter "*.java" |
    ForEach-Object { Resolve-Path -Relative -LiteralPath $_.FullName })
$compileArgs = @("-encoding", "UTF-8", "-source", "8", "-target", "8", "-Xlint:all,-options",
    "-bootclasspath", $androidJar, "-classpath", "libs\libxposed-api-102.0.0.jar;$stubOut",
    "-d", ".build\classes") + $sources
Invoke-Tool $javac $compileArgs

Write-Host "[4/6] d8: dex bytecode"
Invoke-Tool $jarTool @("--create", "--file", ".build\module-classes.jar", "-C", ".build\classes", ".")
Invoke-Tool (Join-Path $tools "d8.bat") @("--release", "--min-api", "29", "--lib", $androidJar,
    "--classpath", "libs\libxposed-api-102.0.0.jar", "--output", ".build\dex", ".build\module-classes.jar")

Write-Host "[5/6] package and align"
$unaligned = Join-Path $build "unaligned.apk"
$aligned = Join-Path $build "aligned.apk"
Copy-Item -LiteralPath $resApk -Destination $unaligned
Add-Type -AssemblyName System.IO.Compression
Add-Type -AssemblyName System.IO.Compression.FileSystem
$archive = [System.IO.Compression.ZipFile]::Open($unaligned, [System.IO.Compression.ZipArchiveMode]::Update)
try {
    $payloads = @(
        @((Join-Path $build "dex\classes.dex"), "classes.dex"),
        @((Join-Path $app "resources\META-INF\xposed\module.prop"), "META-INF/xposed/module.prop"),
        @((Join-Path $app "resources\META-INF\xposed\java_init.list"), "META-INF/xposed/java_init.list"),
        @((Join-Path $app "resources\META-INF\xposed\scope.list"), "META-INF/xposed/scope.list")
    )
    foreach ($payload in $payloads) {
        $entry = $archive.CreateEntry($payload[1], [System.IO.Compression.CompressionLevel]::Optimal)
        $output = $entry.Open()
        $input = [System.IO.File]::OpenRead($payload[0])
        try { $input.CopyTo($output) } finally { $input.Dispose(); $output.Dispose() }
    }
} finally { $archive.Dispose() }
Invoke-Tool (Join-Path $tools "zipalign.exe") @("-f", "-p", "4", $unaligned, $aligned)

Write-Host "[6/6] apksigner: sign"
$apk = Join-Path $dist "DYQuiet-$versionName.apk"
$apksigner = Join-Path $tools "apksigner.bat"
if (-not $Keystore) {
    # The release key is deliberately not committed. CI or a fresh clone can pass
    # -Keystore explicitly; a local developer machine may fall back to its debug key.
    $privateKey = Join-Path $root "signing\dyquiet-debug.jks"
    $androidDebugKey = Join-Path $env:USERPROFILE ".android\debug.keystore"
    if (Test-Path -LiteralPath $privateKey) { $Keystore = $privateKey }
    elseif (Test-Path -LiteralPath $androidDebugKey) { $Keystore = $androidDebugKey }
    else { throw "No signing keystore found. Pass -Keystore, or create the standard Android debug keystore." }
}
if (-not (Test-Path -LiteralPath $Keystore)) { throw "Signing keystore not found: $Keystore" }
Invoke-Tool $apksigner @("sign", "--ks", $Keystore,
    "--ks-key-alias", $KeystoreAlias, "--ks-pass", "pass:$KeystorePass", "--key-pass", "pass:$KeystorePass",
    "--v1-signing-enabled", "false", "--v2-signing-enabled", "true", "--v3-signing-enabled", "true",
    "--out", $apk, $aligned)
Invoke-Tool $apksigner @("verify", "--verbose", "--print-certs", $apk)
Write-Host "Built $apk (versionName=$versionName, versionCode=$versionCode)"
