<#
.SYNOPSIS
  Builds Budgetly into a standalone Windows app (no Java needed on the target PC).

.PARAMETER Type
  app-image : a folder with Budgetly.exe inside. Needs only the JDK. START HERE to test.
  exe       : a double-click installer (Start-menu entry, desktop shortcut, uninstaller).
  msi       : same, as an .msi package.
  exe/msi also need the WiX Toolset 3.x (https://github.com/wixtoolset/wix3/releases) on PATH.

.EXAMPLE
  .\packaging\package-windows.ps1                 # quick test build
  .\packaging\package-windows.ps1 -Type exe       # real installer
#>
param(
    [ValidateSet("app-image", "exe", "msi")] [string]$Type = "app-image",
    [switch]$SkipTests
)

$ErrorActionPreference = "Stop"
Set-Location (Split-Path $PSScriptRoot -Parent)       # project root, wherever the script was started from

function Require($cmd, $hint) {
    if (-not (Get-Command $cmd -ErrorAction SilentlyContinue)) { throw "'$cmd' was not found. $hint" }
}
Require "mvn" "Install Maven and add it to PATH."
Require "jpackage" "Use a full JDK 21 (not a JRE) and make sure its bin folder is on PATH."
if ($Type -ne "app-image") {
    if (-not (Get-Command "candle.exe" -ErrorAction SilentlyContinue)) {
        throw "Building an installer needs WiX Toolset 3.x (candle.exe / light.exe) on PATH. Use -Type app-image to skip it."
    }
}

# Version comes from pom.xml so there is only one place to change it
$version = ([xml](Get-Content pom.xml)).project.version
Write-Host "==> Building Budgetly $version" -ForegroundColor Cyan

$mvnArgs = @("-q", "clean", "package")
if ($SkipTests) { $mvnArgs += "-DskipTests" }
& mvn @mvnArgs
if ($LASTEXITCODE -ne 0) { throw "Maven build failed" }

$jar = "target\budgetly-$version.jar"
if (-not (Test-Path $jar)) { throw "Expected $jar was not produced" }

# jpackage wants a clean input folder holding just the app jar
Remove-Item target\dist, target\installer -Recurse -Force -ErrorAction SilentlyContinue
New-Item -ItemType Directory target\dist | Out-Null
Copy-Item $jar target\dist\budgetly.jar

$jpackageArgs = @(
    "--type", $Type,
    "--name", "Budgetly",
    "--app-version", $version,
    "--vendor", "Budgetly",
    "--description", "Expense and budget tracker",
    "--input", "target\dist",
    "--main-jar", "budgetly.jar",
    "--main-class", "com.budgetly.Launcher",
    "--dest", "target\installer",
    "--icon", "packaging\budgetly.ico",
    # Modules bundled into the private runtime. java.se = the standard library (SQL, XML, desktop...);
    # jdk.localedata is required for Indian number formatting (en-IN), jdk.charsets for non-UTF-8 text.
    "--add-modules", "java.se,jdk.unsupported,jdk.localedata,jdk.charsets",
    "--java-options", "-Dfile.encoding=UTF-8",
    "--java-options", "-Xmx512m"
)
if ($Type -ne "app-image") {
    $jpackageArgs += @("--win-menu", "--win-menu-group", "Budgetly", "--win-shortcut", "--win-dir-chooser",
               "--win-per-user-install",
               "--win-upgrade-uuid", "62bce9e2-6c5a-454c-9567-fe42ceec4dbf")    # fixed id: a newer installer upgrades the old install in place
}

Write-Host "==> Running jpackage ($Type)" -ForegroundColor Cyan
& jpackage @jpackageArgs
if ($LASTEXITCODE -ne 0) { throw "jpackage failed" }

Write-Host ""
Write-Host "Done. Output is in target\installer:" -ForegroundColor Green
Get-ChildItem target\installer | ForEach-Object { "  " + $_.Name }
if ($Type -eq "app-image") { Write-Host "Run it: target\installer\Budgetly\Budgetly.exe" }
