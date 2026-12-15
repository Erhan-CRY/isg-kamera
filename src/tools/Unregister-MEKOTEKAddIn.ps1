param(
    [string]$AddInPath = "",
    [string]$InstallDirectory = (Join-Path $env:ProgramFiles "MEKOTEK\CAD Add-In")
)

$ErrorActionPreference = "Stop"

$identity = [Security.Principal.WindowsIdentity]::GetCurrent()
$principal = New-Object Security.Principal.WindowsPrincipal($identity)
if (-not $principal.IsInRole([Security.Principal.WindowsBuiltInRole]::Administrator)) {
    throw "COM ve HKLM kaydını kaldırmak için bu betiği yönetici olarak çalıştırın."
}

if (Get-Process -Name "SLDWORKS" -ErrorAction SilentlyContinue) {
    throw "Kaldırmadan önce SolidWorks'ü tamamen kapatın."
}

$regAsm = Join-Path $env:WINDIR "Microsoft.NET\Framework64\v4.0.30319\regasm.exe"
if (-not (Test-Path -LiteralPath $regAsm -PathType Leaf)) {
    throw "64-bit RegAsm bulunamadı: $regAsm"
}

$installDirectory = [IO.Path]::GetFullPath($InstallDirectory)
$installedDll = Join-Path $installDirectory "MEKOTEK.CAD.AddIn.dll"
$removeInstallDirectory = $false

if (-not [string]::IsNullOrWhiteSpace($AddInPath)) {
    $resolvedPath = (Resolve-Path -LiteralPath $AddInPath -ErrorAction Stop).Path
    if ((Get-Item -LiteralPath $resolvedPath).PSIsContainer) {
        $resolvedPath = Join-Path $resolvedPath "MEKOTEK.CAD.AddIn.dll"
    }
    $unregisterDll = $resolvedPath
    $removeInstallDirectory = [string]::Equals(
        [IO.Path]::GetFullPath($unregisterDll),
        [IO.Path]::GetFullPath($installedDll),
        [StringComparison]::OrdinalIgnoreCase)
}
elseif (Test-Path -LiteralPath $installedDll -PathType Leaf) {
    $unregisterDll = $installedDll
    $removeInstallDirectory = $true
}
else {
    $candidates = @(
        (Join-Path $PSScriptRoot "MEKOTEK.CAD.AddIn.dll"),
        (Join-Path $PSScriptRoot "..\artifacts\addin\MEKOTEK.CAD.AddIn.dll"),
        (Join-Path $PSScriptRoot "..\MEKOTEK.CAD.AddIn\bin\Release\net48\MEKOTEK.CAD.AddIn.dll")
    )
    $candidate = $candidates | Where-Object { Test-Path -LiteralPath $_ -PathType Leaf } | Select-Object -First 1
    if (-not $candidate) {
        throw "Kayıt kaldırılacak Add-In DLL'i bulunamadı. -AddInPath verin."
    }
    $unregisterDll = (Resolve-Path -LiteralPath $candidate).Path
}

& $regAsm /unregister $unregisterDll
if ($LASTEXITCODE -ne 0) {
    throw "64-bit RegAsm kaldırma başarısız oldu. ExitCode=$LASTEXITCODE"
}

if ($removeInstallDirectory -and (Test-Path -LiteralPath $installDirectory -PathType Container)) {
    Remove-Item -LiteralPath $installDirectory -Recurse -Force
}

Write-Host "MEKOTEK CAD AUTOMATION Add-In kaydı kaldırıldı."
Write-Host "Kaldırma aynı kullanıcı hesabında yapılmalıdır; SolidWorks startup tercihi o hesaptan temizlenir."
