param(
    [string]$AddInPath = "",
    [string]$InstallDirectory = (Join-Path $env:ProgramFiles "MEKOTEK\CAD Add-In"),
    [switch]$ReplaceExisting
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
if (-not [Environment]::Is64BitOperatingSystem -or [Environment]::OSVersion.Version.Major -lt 10) {
    throw "MEKOTEK CAD Add-In yalnızca Windows 10/11 x64 üzerinde desteklenir."
}

$architecture = $env:PROCESSOR_ARCHITECTURE
if ($env:PROCESSOR_ARCHITEW6432) {
    $architecture = $env:PROCESSOR_ARCHITEW6432
}
if ($architecture -ne "AMD64") {
    throw "SolidWorks 2025 Add-In için AMD64/x64 işlemci gerekir. Bulunan: $architecture"
}

$registry = [Microsoft.Win32.RegistryKey]::OpenBaseKey(
    [Microsoft.Win32.RegistryHive]::LocalMachine,
    [Microsoft.Win32.RegistryView]::Registry64)
try {
    $frameworkKey = $registry.OpenSubKey("SOFTWARE\Microsoft\NET Framework Setup\NDP\v4\Full")
    if ($null -eq $frameworkKey) {
        throw ".NET Framework 4.8 bulunamadı. Çevrimdışı kurulum betiği runtime indirmez."
    }
    try {
        $frameworkRelease = $frameworkKey.GetValue("Release", 0)
    }
    finally {
        $frameworkKey.Dispose()
    }
}
finally {
    $registry.Dispose()
}
if ([int]$frameworkRelease -lt 528040) {
    throw ".NET Framework 4.8 veya daha yenisi gerekir."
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
$installedDll = Join-Path $installDirectory "MEKOTEK.CAD.AddIn.dll"
if (Test-Path -LiteralPath $installDirectory -PathType Container) {
    $existingFiles = @(Get-ChildItem -LiteralPath $installDirectory -Force)
    if ((Test-Path -LiteralPath $installedDll -PathType Leaf)) {
        if (-not $ReplaceExisting) {
            $answer = Read-Host "MEKOTEK Add-In zaten kurulu. Aynı adlı uygulama dosyaları güncellensin mi? (E/H)"
            if ($answer -notmatch "^(E|e|Y|y)$") {
                throw "Add-In güncellemesi iptal edildi; mevcut dosyalar değiştirilmedi."
            }
        }
    }
    elseif ($existingFiles.Count -gt 0) {
        throw "Hedef klasör boş değil ve mevcut MEKOTEK Add-In'i olarak tanınmıyor. Hiçbir dosyanın üzerine yazılmadı: $installDirectory"
    }
}

New-Item -ItemType Directory -Path $installDirectory -Force | Out-Null
foreach ($file in $sourceFiles) {
    Copy-Item -LiteralPath $file.FullName -Destination $installDirectory -Force
}

& $regAsm /codebase $installedDll
if ($LASTEXITCODE -ne 0) {
    throw "64-bit RegAsm kaydı başarısız oldu. ExitCode=$LASTEXITCODE"
}

$marker = [ordered]@{
    Product = "MEKOTEK CAD AUTOMATION"
    Component = "SolidWorks Add-In"
    InstallDirectory = $installDirectory
    InstalledAtUtc = [DateTime]::UtcNow.ToString("o")
}
$marker | ConvertTo-Json | Set-Content -LiteralPath (Join-Path $installDirectory ".mekotek-addin-install.json") -Encoding UTF8

Write-Host "MEKOTEK CAD AUTOMATION SolidWorks Add-In kuruldu: $installDirectory"
Write-Host "SolidWorks 2025'i açın; Araçlar > Eklentiler içinde MEKOTEK'i etkinleştirin."
Write-Host "Kurulum aynı kullanıcı hesabının başlangıç tercihini etkinleştirir; farklı bir yönetici hesabı kullanmayın."
