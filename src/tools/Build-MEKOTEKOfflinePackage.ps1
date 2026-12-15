[CmdletBinding()]
param(
    [Parameter(Mandatory = $true)][string]$StandalonePublishDirectory,
    [Parameter(Mandatory = $true)][string]$AddInPublishDirectory,
    [string]$RepositoryRoot = (Resolve-Path (Join-Path $PSScriptRoot "..\..")),
    [string]$OutputDirectory = (Join-Path $PSScriptRoot "..\artifacts\offline-installer"),
    [string]$CommitSha = $env:GITHUB_SHA
)

$ErrorActionPreference = "Stop"
Set-StrictMode -Version Latest

function Copy-DirectoryContents {
    param(
        [Parameter(Mandatory = $true)][string]$Source,
        [Parameter(Mandatory = $true)][string]$Destination
    )

    $resolvedSource = [IO.Path]::GetFullPath($Source)
    if (-not (Test-Path -LiteralPath $resolvedSource -PathType Container)) {
        throw "Kaynak klasör bulunamadı: $resolvedSource"
    }
    New-Item -ItemType Directory -Path $Destination -Force | Out-Null
    Get-ChildItem -LiteralPath $resolvedSource -Force | ForEach-Object {
        Copy-Item -LiteralPath $_.FullName -Destination (Join-Path $Destination $_.Name) -Recurse -Force
    }
}

function Copy-SourceTree {
    param(
        [Parameter(Mandatory = $true)][string]$Source,
        [Parameter(Mandatory = $true)][string]$Destination
    )

    $resolvedSource = [IO.Path]::GetFullPath($Source)
    if (-not (Test-Path -LiteralPath $resolvedSource -PathType Container)) {
        throw "Kaynak ağaç bulunamadı: $resolvedSource"
    }

    $resolvedDestination = [IO.Path]::GetFullPath($Destination)
    $excludedSegments = @("bin", "obj", "TestResults", ".vs", "artifacts")
    $files = Get-ChildItem -LiteralPath $resolvedSource -Recurse -File -Force
    foreach ($file in $files) {
        $relativePath = [IO.Path]::GetRelativePath($resolvedSource, $file.FullName)
        $segments = $relativePath -split "[\\/]"
        if (@($segments | Where-Object { $_ -in $excludedSegments }).Count -gt 0) {
            continue
        }

        $destinationPath = Join-Path $resolvedDestination $relativePath
        $destinationParent = Split-Path -Parent $destinationPath
        New-Item -ItemType Directory -Path $destinationParent -Force | Out-Null
        Copy-Item -LiteralPath $file.FullName -Destination $destinationPath -Force
    }
}

function Assert-RequiredFiles {
    param([Parameter(Mandatory = $true)][string[]]$Paths)
    foreach ($path in $Paths) {
        if (-not (Test-Path -LiteralPath $path -PathType Leaf)) {
            throw "Offline paket için gerekli dosya bulunamadı: $path"
        }
    }
}

$RepositoryRoot = [IO.Path]::GetFullPath($RepositoryRoot)
$StandalonePublishDirectory = [IO.Path]::GetFullPath($StandalonePublishDirectory)
$AddInPublishDirectory = [IO.Path]::GetFullPath($AddInPublishDirectory)
$OutputDirectory = [IO.Path]::GetFullPath($OutputDirectory)
$bundleDirectory = Join-Path $OutputDirectory "MEKOTEK-CAD-Phase1-Offline"
$checksumPath = Join-Path $bundleDirectory "SHA256SUMS.txt"

if (-not (Test-Path -LiteralPath $RepositoryRoot -PathType Container)) {
    throw "Repository klasörü bulunamadı: $RepositoryRoot"
}
if (-not (Test-Path -LiteralPath $StandalonePublishDirectory -PathType Container)) {
    throw "Standalone publish klasörü bulunamadı: $StandalonePublishDirectory"
}
if (-not (Test-Path -LiteralPath $AddInPublishDirectory -PathType Container)) {
    throw "Add-In publish klasörü bulunamadı: $AddInPublishDirectory"
}
if (Test-Path -LiteralPath $bundleDirectory) {
    throw "Paket çıktı klasörü zaten var. Hiçbir dosyanın üzerine yazılmadı: $bundleDirectory"
}

New-Item -ItemType Directory -Path $OutputDirectory -Force | Out-Null
New-Item -ItemType Directory -Path $bundleDirectory | Out-Null
$standaloneDirectory = Join-Path $bundleDirectory "Standalone"
$addInDirectory = Join-Path $bundleDirectory "AddIn"
$toolsDirectory = Join-Path $bundleDirectory "Tools"
$sourceDirectory = Join-Path $bundleDirectory "Source"
Copy-DirectoryContents -Source $StandalonePublishDirectory -Destination $standaloneDirectory
Copy-DirectoryContents -Source $AddInPublishDirectory -Destination $addInDirectory
New-Item -ItemType Directory -Path $toolsDirectory | Out-Null
New-Item -ItemType Directory -Path $sourceDirectory | Out-Null

$toolFiles = @(
    "Install-MEKOTEKStandalone.ps1",
    "Install-MEKOTEKStandalone.cmd",
    "Uninstall-MEKOTEKStandalone.ps1",
    "Uninstall-MEKOTEKStandalone.cmd"
)
foreach ($toolFile in $toolFiles) {
    $toolSource = Join-Path $PSScriptRoot $toolFile
    if (-not (Test-Path -LiteralPath $toolSource -PathType Leaf)) {
        throw "Standalone kurulum betiği bulunamadı: $toolSource"
    }
    Copy-Item -LiteralPath $toolSource -Destination (Join-Path $toolsDirectory $toolFile)
}

$rootToolFiles = @(
    "Install-MEKOTEK.ps1",
    "Install-MEKOTEK.cmd",
    "Uninstall-MEKOTEK.ps1",
    "Uninstall-MEKOTEK.cmd"
)
foreach ($toolFile in $rootToolFiles) {
    $toolSource = Join-Path $PSScriptRoot $toolFile
    if (-not (Test-Path -LiteralPath $toolSource -PathType Leaf)) {
        throw "Paket giriş betiği bulunamadı: $toolSource"
    }
    Copy-Item -LiteralPath $toolSource -Destination (Join-Path $bundleDirectory $toolFile)
}

$licenseSource = Join-Path $RepositoryRoot "LICENSE"
$installationGuideSource = Join-Path $RepositoryRoot "docs\mekotek-cad\OFFLINE-INSTALLATION.md"
$sourceSolution = Join-Path $RepositoryRoot "src\MekotekCAD.sln"
$sourceProps = Join-Path $RepositoryRoot "src\Directory.Build.props"
Assert-RequiredFiles -Paths @($licenseSource, $installationGuideSource, $sourceSolution, $sourceProps)
Copy-Item -LiteralPath $licenseSource -Destination (Join-Path $bundleDirectory "LICENSE")
Copy-Item -LiteralPath $installationGuideSource -Destination (Join-Path $bundleDirectory "OFFLINE-INSTALLATION.md")

$sourceSrc = Join-Path $sourceDirectory "src"
New-Item -ItemType Directory -Path $sourceSrc | Out-Null
Copy-Item -LiteralPath $sourceSolution -Destination (Join-Path $sourceSrc "MekotekCAD.sln")
Copy-Item -LiteralPath $sourceProps -Destination (Join-Path $sourceSrc "Directory.Build.props")
$projectDirectories = Get-ChildItem -LiteralPath (Join-Path $RepositoryRoot "src") -Directory -Filter "MEKOTEK.CAD.*"
if ($projectDirectories.Count -ne 11) {
    throw "Kaynak paketinde 11 MEKOTEK.CAD projesi bekleniyordu; bulunan: $($projectDirectories.Count)"
}
foreach ($projectDirectory in $projectDirectories) {
    Copy-SourceTree -Source $projectDirectory.FullName -Destination (Join-Path $sourceSrc $projectDirectory.Name)
}
Copy-SourceTree -Source (Join-Path $RepositoryRoot "src\tools") -Destination (Join-Path $sourceSrc "tools")
Copy-SourceTree -Source (Join-Path $RepositoryRoot "docs\mekotek-cad") -Destination (Join-Path $sourceDirectory "docs\mekotek-cad")
Copy-Item -LiteralPath $licenseSource -Destination (Join-Path $sourceDirectory "LICENSE")

$workflowSource = Join-Path $RepositoryRoot ".github\workflows\mekotek-cad.yml"
if (Test-Path -LiteralPath $workflowSource -PathType Leaf) {
    $workflowDestination = Join-Path $sourceDirectory ".github\workflows"
    New-Item -ItemType Directory -Path $workflowDestination -Force | Out-Null
    Copy-Item -LiteralPath $workflowSource -Destination (Join-Path $workflowDestination "mekotek-cad.yml")
}

$commit = if ([string]::IsNullOrWhiteSpace($CommitSha)) { "unknown" } else { $CommitSha }
$buildInfo = [ordered]@{
    Product = "MEKOTEK CAD AUTOMATION"
    Phase = 1
    Version = "0.1.0"
    Target = "Windows 10/11 x64; .NET Framework 4.8+; SolidWorks 2025 for CAD connection"
    RuntimeInternetRequired = $false
    SourceCommit = $commit
    BuiltAtUtc = [DateTime]::UtcNow.ToString("o")
    FeatureScope = "SolidWorks 2025 connection and active-document metadata only"
}
$buildInfo | ConvertTo-Json -Depth 5 | Set-Content -LiteralPath (Join-Path $bundleDirectory "BUILD-INFO.json") -Encoding UTF8

$firstReadme = @"
MEKOTEK CAD AUTOMATION - ASAMA 1 / CEVRIMDISI WINDOWS PAKETI

1) Zip dosyasinin tamamini bos bir klasore cikarin.
2) Install-MEKOTEK.cmd dosyasini calistirin.
3) Standalone, SolidWorks Add-In veya ikisi secenegini secin.

Standalone kurulum kullanici hesabina yapilir; yonetici izni gerekmez.
Add-In icin SolidWorks 2025 kapali olmali ve UAC yonetici izni gerekir.
Gereksinim: Windows 10/11 x64 ve .NET Framework 4.8 veya yenisi.
Kurulum runtime indirmez; SolidWorks lisansini veya SolidWorks kurulumunu icermez.

AŞAMA 1 KAPSAMI: SolidWorks baglantisi ve aktif dokuman bilgisi.
DXF/DWG, PDF/STEP, Excel BOM ve diger uretim modulleri tamamlanmamistir.
Kurulum ayrintilari: OFFLINE-INSTALLATION.md
Lisans ve iliskili kaynak: LICENSE ve Source klasoru
"@
$firstReadme | Set-Content -LiteralPath (Join-Path $bundleDirectory "README-FIRST.txt") -Encoding UTF8

$requiredFiles = @(
    (Join-Path $bundleDirectory "Install-MEKOTEK.cmd"),
    (Join-Path $bundleDirectory "Uninstall-MEKOTEK.cmd"),
    (Join-Path $standaloneDirectory "MEKOTEK.CAD.UI.exe"),
    (Join-Path $standaloneDirectory "SolidWorks.Interop.sldworks.dll"),
    (Join-Path $addInDirectory "MEKOTEK.CAD.AddIn.dll"),
    (Join-Path $addInDirectory "SolidWorks.Interop.sldworks.dll"),
    (Join-Path $addInDirectory "Install-MEKOTEKAddIn.cmd"),
    (Join-Path $addInDirectory "Uninstall-MEKOTEKAddIn.cmd"),
    (Join-Path $bundleDirectory "LICENSE"),
    (Join-Path $bundleDirectory "OFFLINE-INSTALLATION.md"),
    (Join-Path $sourceSrc "MekotekCAD.sln"),
    (Join-Path $toolsDirectory "Install-MEKOTEKStandalone.ps1"),
    (Join-Path $toolsDirectory "Uninstall-MEKOTEKStandalone.ps1")
)
Assert-RequiredFiles -Paths $requiredFiles

$packageFiles = Get-ChildItem -LiteralPath $bundleDirectory -Recurse -File |
    Sort-Object FullName
$checksumLines = foreach ($file in $packageFiles) {
    $relativePath = [IO.Path]::GetRelativePath($bundleDirectory, $file.FullName).Replace("\", "/")
    $fileHash = (Get-FileHash -LiteralPath $file.FullName -Algorithm SHA256).Hash.ToLowerInvariant()
    "$fileHash  $relativePath"
}
$checksumLines | Set-Content -LiteralPath $checksumPath -Encoding ASCII

foreach ($checksumLine in $checksumLines) {
    $parts = $checksumLine -split "  ", 2
    $relativePath = $parts[1].Replace("/", [string][IO.Path]::DirectorySeparatorChar)
    $filePath = Join-Path $bundleDirectory $relativePath
    $actualHash = (Get-FileHash -LiteralPath $filePath -Algorithm SHA256).Hash.ToLowerInvariant()
    if ($actualHash -ne $parts[0]) {
        throw "SHA-256 doğrulaması başarısız oldu: $relativePath"
    }
}

Assert-RequiredFiles -Paths @($requiredFiles + $checksumPath)
Write-Host "Offline installer bundle assembled: $bundleDirectory"
Write-Host "SHA-256 manifest created: $checksumPath"
