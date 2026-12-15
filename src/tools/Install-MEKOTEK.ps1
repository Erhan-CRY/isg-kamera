[CmdletBinding()]
param(
    [ValidateSet("Standalone", "AddIn", "Both")]
    [string]$Component
)

$ErrorActionPreference = "Stop"
Set-StrictMode -Version Latest

if ([string]::IsNullOrWhiteSpace($Component)) {
    Write-Host "MEKOTEK CAD AUTOMATION - Cevirimdışı kurulum"
    Write-Host "1. Standalone WPF uygulamasi (kullanici hesabina, yonetici gerekmez)"
    Write-Host "2. SolidWorks 2025 COM Add-In (UAC/yönetici izni gerekir)"
    Write-Host "3. Ikisini de kur"
    Write-Host "0. Iptal"
    $choice = Read-Host "Seciminiz"
    switch ($choice) {
        "1" { $Component = "Standalone" }
        "2" { $Component = "AddIn" }
        "3" { $Component = "Both" }
        default {
            Write-Host "Kurulum baslatilmadi."
            return
        }
    }
}

$standaloneInstaller = Join-Path $PSScriptRoot "Tools\Install-MEKOTEKStandalone.ps1"
$standaloneSource = Join-Path $PSScriptRoot "Standalone"
$addInInstaller = Join-Path $PSScriptRoot "AddIn\Install-MEKOTEKAddIn.cmd"

if (($Component -eq "Standalone") -or ($Component -eq "Both")) {
    if ((-not (Test-Path -LiteralPath $standaloneInstaller -PathType Leaf)) -or (-not (Test-Path -LiteralPath $standaloneSource -PathType Container))) {
        throw "Offline paket eksik: Tools\Install-MEKOTEKStandalone.ps1 veya Standalone klasoru bulunamadi. Zip paketinin tamamini cikarip tekrar deneyin."
    }
    & $standaloneInstaller -SourceDirectory $standaloneSource
}

if ($Component -in @("AddIn", "Both")) {
    if (-not (Test-Path -LiteralPath $addInInstaller -PathType Leaf)) {
        throw "Offline paket eksik: AddIn\Install-MEKOTEKAddIn.cmd bulunamadi."
    }
    Write-Host "Add-In kurulumu icin SolidWorks 2025 kapali olmali. UAC penceresinde ayni Windows hesabina izin verin."
    & $env:ComSpec /d /c "`"$addInInstaller`""
    $addInExitCode = $LASTEXITCODE
    if ($addInExitCode -ne 0) {
        throw "Add-In kurulum betigi basarisiz oldu veya yetki verilmedi. ExitCode=$addInExitCode"
    }
}

Write-Host "Secilen MEKOTEK CAD bilesenleri icin kurulum adimlari tamamlandi."
