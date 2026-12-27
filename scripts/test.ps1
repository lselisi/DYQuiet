param([string]$Jdk = "$env:USERPROFILE\.jdks")

# Pure-JVM regression tests; no device, Android runtime, or test framework required.
$ErrorActionPreference = "Stop"
$root = Split-Path $PSScriptRoot -Parent
Push-Location $root
$javac = Join-Path $Jdk "bin\javac.exe"
$java = Join-Path $Jdk "bin\java.exe"
$out = ".build\test-classes"
if (Test-Path -LiteralPath $out) { Remove-Item -LiteralPath $out -Recurse -Force }
New-Item -ItemType Directory -Force -Path $out | Out-Null
$sources = @(
    "tests\src\io\lselisi\dyquiet\core\DyQuietCoreTest.java",
    "app\src\main\java\io\lselisi\dyquiet\core\NoticeAccess.java",
    "app\src\main\java\io\lselisi\dyquiet\core\NoticePreviewPolicy.java",
    "app\src\main\java\io\lselisi\dyquiet\rules\UnreadRules.java",
    "app\src\main\java\io\lselisi\dyquiet\rules\PushRules.java",
    "app\src\main\java\io\lselisi\dyquiet\rules\DyQuietRules.java",
    "app\src\main\java\io\lselisi\dyquiet\rules\NoticeRule.java"
)
& $javac -encoding UTF-8 -Xlint:all -d $out @sources
if ($LASTEXITCODE -ne 0) { throw "Test compilation failed" }
& $java -ea -cp $out io.lselisi.dyquiet.core.DyQuietCoreTest
if ($LASTEXITCODE -ne 0) { throw "Tests failed" }
