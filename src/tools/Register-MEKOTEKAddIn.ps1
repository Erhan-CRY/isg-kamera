param(
    [string]$AddInPath = "",
    [string]$InstallDirectory = (Join-Path $env:ProgramFiles "MEKOTEK\CAD Add-In")
)

$ErrorActionPreference = "Stop"

function Resolve-AddInSource {
    param([string]$RequestedPath)

    if (-not [string]::IsNullOrWhiteSpace($RequestedPath)) {
        $resolved = (Resolve-Path -LiteralPath $RequestedPath -ErrorAction Stop).Path
        if ((Get-Item -LiteralPath $resolved).PSIsContainer) {
            $resolved = Join-Path $resolved "MEKOTEK.CAD.AddIn.dll"
        }
        return $resolved
    }

    $candidates = @(
        (Join-Path $PSScriptRoot "MEKOTEK.CAD.AddIn.dll"),
        (Join-Path $PSScriptRoot "..\artifacts\addin\MEKOTEK.CAD.AddIn.dll"),
        (Join-Path $PSScriptRoot "..\MEKOTEK.CAD.AddIn\bin\Release\net48\MEKOTEK.CAD.AddIn.dll")
    )

    foreach ($candidate in $candidates) {
        if (Test-Path -LiteralPath $candidate -PathType Leaf) {
            return (Resolve-Path -LiteralPath $candidate).Path
        }
    }

    throw "MEKOTEK.CAD.AddIn.dll bulunamadı. Release publish klasörünü çıkarın veya -AddInPath verin."
}

$identity = [Security.Principal.WindowsIdentity]::GetCurrent()
$principal = New-Object Security.Principal.WindowsPrincipal($identity)
if (-not $principal.IsInRole([Security.Principal.WindowsBuiltInRole]::Administrator)) {
    throw "COM ve HKLM kaydı için bu betiği yönetici olarak çalıştırın."
}

if (Get-Process -Name "SLDWORKS" -ErrorAction SilentlyContinue) {
    throw "Kurulumdan önce SolidWorks'ü tamamen kapatın."
}

$regAsm = Join-Path $env:WINDIR "Microsoft.NET\Framework64\v4.0.30319\regasm.exe"
if (-not (Test-Path -LiteralPath $regAsm -PathType Leaf)) {
    throw "64-bit RegAsm bulunamadı: $regAsm"
}

$sourceDll = Resolve-AddInSource -RequestedPath $AddInPath
$sourceDirectory = Split-Path -Parent $sourceDll
$interopPath = Join-Path $sourceDirectory "SolidWorks.Interop.sldworks.dll"
if (-not (Test-Path -LiteralPath $interopPath -PathType Leaf)) {
    throw "SolidWorks 2025 interop bağımlılığı eksik: $interopPath. Publish klasöründeki tüm dosyaları birlikte kullanın."
}

$sourceFiles = Get-ChildItem -LiteralPath $sourceDirectory -File |
    Where-Object { $_.Extension -in @(".dll", ".config") }
if (-not ($sourceFiles | Where-Object { $_.Name -eq "MEKOTEK.CAD.AddIn.dll" })) {
    throw "Kaynak klasörde MEKOTEK.CAD.AddIn.dll bulunamadı: $sourceDirectory"
}

$installDirectory = [IO.Path]::GetFullPath($InstallDirectory)
New-Item -ItemType Directory -Path $installDirectory -Force | Out-Null
foreach ($file in $sourceFiles) {
    Copy-Item -LiteralPath $file.FullName -Destination $installDirectory -Force
}

$installedDll = Join-Path $installDirectory "MEKOTEK.CAD.AddIn.dll"
& $regAsm /codebase $installedDll
if ($LASTEXITCODE -ne 0) {
    throw "64-bit RegAsm kaydı başarısız oldu. ExitCode=$LASTEXITCODE"
}

Write-Host "MEKOTEK CAD AUTOMATION SolidWorks Add-In kuruldu: $installDirectory"
Write-Host "SolidWorks 2025'i açın; Araçlar > Eklentiler içinde MEKOTEK'i etkinleştirin."
Write-Host "Kurulum aynı kullanıcı hesabının başlangıç tercihini etkinleştirir; farklı bir yönetici hesabı kullanmayın."
