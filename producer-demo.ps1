[CmdletBinding()]
param(
    [ValidateRange(1, 100)]
    [int]$Batches = 1,

    [ValidateRange(0, 1000)]
    [int]$IntervalMs = 1000,

    [string]$Bootstrap = "",

    [Nullable[long]]$Seed = $null,

    [string]$Output = "",

    [switch]$AllowHourCross,

    [switch]$SkipBuild
)

$ErrorActionPreference = "Stop"
$projectRoot = Split-Path -Parent $PSScriptRoot
Set-Location $projectRoot

if (-not $SkipBuild) {
    & mvn -B -ntp -DskipTests package
    if ($LASTEXITCODE -ne 0) {
        throw "Maven 打包失败。"
    }
}

$jarPath = Join-Path $projectRoot "target\library-1.0.0.jar"
if (-not (Test-Path $jarPath)) {
    throw "未找到 $jarPath，请先执行 mvn package。"
}

if ([string]::IsNullOrWhiteSpace($Bootstrap)) {
    if (-not [string]::IsNullOrWhiteSpace($env:LIBRARY_KAFKA_BOOTSTRAP)) {
        $Bootstrap = $env:LIBRARY_KAFKA_BOOTSTRAP
    } else {
        $Bootstrap = "192.168.85.128:9092"
    }
}

$javaArgs = @(
    "-Dloader.main=com.yzh1019.library.producer.LibraryProducer",
    "-cp",
    $jarPath,
    "org.springframework.boot.loader.launch.PropertiesLauncher",
    "--batches=$Batches",
    "--interval-ms=$IntervalMs"
)


if ($null -ne $Seed) {
    $javaArgs += "--seed=$Seed"
}

if ($AllowHourCross) {
    $javaArgs += "--allow-hour-cross=true"
}

if (-not [string]::IsNullOrWhiteSpace($Output)) {
    $javaArgs += "--output=$Output"
} else {
    $javaArgs += "--bootstrap=$Bootstrap"
}

& java @javaArgs
if ($LASTEXITCODE -ne 0) {
    throw "LibraryProducer 退出码为 $LASTEXITCODE。"
}
