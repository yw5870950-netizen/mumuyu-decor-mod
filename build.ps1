# 沐沐雨的装饰 · 一键构建脚本
# 用法：右键"用 PowerShell 运行"，或 powershell -ExecutionPolicy Bypass -File build.ps1
$ErrorActionPreference = 'Stop'
$ProgressPreference = 'SilentlyContinue'
$root = Split-Path -Parent $MyInvocation.MyCommand.Path
$base = Split-Path -Parent $root
$build = Join-Path $base '_build'
New-Item -ItemType Directory -Force -Path $build | Out-Null

function Get-Java17 {
    $java = Get-Command java -ErrorAction SilentlyContinue
    if ($java) { $v = (& $java.Source -version 2>&1 | Select-Object -First 1); if ($v -match '17') { return $java.Source } }
    $jdkDir = Join-Path $build 'jdk17'
    $javaExe = Join-Path $jdkDir 'bin\java.exe'
    if (Test-Path $javaExe) { return $javaExe }
    Write-Host "下载 JDK 17 ..."
    $zip = Join-Path $build 'jdk17.zip'
    if (-not (Test-Path $zip)) { curl.exe -L -o $zip 'https://api.adoptium.net/v3/binary/latest/17/ga/windows/x64/jdk/hotspot/normal/eclipse' }
    $extract = Join-Path $build 'jdk17_extract'
    Expand-Archive -Path $zip -DestinationPath $extract -Force
    $first = Get-ChildItem $extract -Directory | Select-Object -First 1
    Move-Item $first.FullName $jdkDir -Force
    return (Join-Path $jdkDir 'bin\java.exe')
}

function Get-Gradle {
    $gradleDir = Join-Path $build 'gradle-8.1.1'
    $gradleBat = Join-Path $gradleDir 'bin\gradle.bat'
    if (Test-Path $gradleBat) { return $gradleBat }
    Write-Host "下载 Gradle 8.1.1 ..."
    $zip = Join-Path $build 'gradle-8.1.1-bin.zip'
    if (-not (Test-Path $zip)) { curl.exe -L -o $zip 'https://services.gradle.org/distributions/gradle-8.1.1-bin.zip' }
    Expand-Archive -Path $zip -DestinationPath $build -Force
    return $gradleBat
}

$java = Get-Java17
Write-Host "JDK17: $java"
$env:JAVA_HOME = Split-Path (Split-Path $java)
$env:Path = "$env:JAVA_HOME\bin;$env:Path"

$gradle = Get-Gradle
Write-Host "开始构建（首次会下载 Forge/Minecraft 依赖，耗时较长，请耐心）..."
Set-Location $root
& $gradle build --no-daemon
if ($LASTEXITCODE -ne 0) { Write-Host "构建失败，请把上面报错发我"; exit $LASTEXITCODE }

$dist = Join-Path $base 'dist'
New-Item -ItemType Directory -Force -Path $dist | Out-Null
Get-ChildItem (Join-Path $root 'build\libs') -Filter '*.jar' | Where-Object { $_.Name -notmatch 'sources|slim|api' } | ForEach-Object { Copy-Item $_.FullName (Join-Path $dist $_.Name) -Force; Write-Host "完成：$dist\$($_.Name)" }
