[CmdletBinding()]
param(
    [ValidateSet("Standalone", "AddIn", "Both")]
    [string]$Component
)

$ErrorActionPreference = "Stop"
Set-StrictMode -Version Latest

if ([string]::IsNullOrWhiteSpace($Component)) {
    Write-Host "MEKOTEK CAD AUTOMATION - Kaldirma"
    Write-Host "1. Standalone WPF uygulamasi"
    Write-Host "2. SolidWorks 2025 COM Add-In (UAC/yönetici izni gerekir)"
    Write-Host "3. Ikisini de kaldir"
    Write-Host "0. Iptal"
    $choice = Read-Host "Seciminiz"
    switch ($choice) {
        "1" { $Component = "Standalone" }
        "2" { $Component = "AddIn" }
        "3" { $Component = "Both" }
        default {
            Write-Host "Kaldirma baslatilmadi."
            return
        }
    }
}

if ($Component -in @("Standalone", "Both")) {
    $standaloneUninstaller = Join-Path $PSScriptRoot "Tools\Uninstall-MEKOTEKStandalone.ps1"
    if (-not (Test-Path -LiteralPath $standaloneUninstaller -PathType Leaf)) {
        throw "Offline paket eksik: Tools\Uninstall-MEKOTEKStandalone.ps1 bulunamadi."
    }
    & $standaloneUninstaller
}

if ($Component -in @("AddIn", "Both")) {
    $installedAddIn = Join-Path $env:ProgramFiles "MEKOTEK\CAD Add-In\MEKOTEK.CAD.AddIn.dll"
    $addInUninstaller = Join-Path $PSScriptRoot "AddIn\Uninstall-MEKOTEKAddIn.cmd"
    if (Test-Path -LiteralPath $installedAddIn -PathType Leaf) {
        if (-not (Test-Path -LiteralPath $addInUninstaller -PathType Leaf)) {
            throw "Offline paket eksik: AddIn\Uninstall-MEKOTEKAddIn.cmd bulunamadi."
        }
        Write-Host "Add-In kaldirma icin SolidWorks 2025 kapali olmali. UAC penceresinde ayni Windows hesabina izin verin."
        & $env:ComSpec /d /c "`"$addInUninstaller`""
        $addInExitCode = $LASTEXITCODE
        if ($addInExitCode -ne 0) {
            throw "Add-In kaldirma betigi basarisiz oldu veya yetki verilmedi. ExitCode=$addInExitCode"
        }
    }
    else {
        Write-Host "Varsayilan MEKOTEK Add-In kurulum klasorunde kaldirilacak bir eklenti bulunamadi."
    }
}

Write-Host "Secilen MEKOTEK CAD bilesenleri icin kaldirma adimlari tamamlandi."
