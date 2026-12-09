param(
    [string]$AddInPath = (Join-Path $PSScriptRoot "..\MEKOTEK.CAD.AddIn\bin\Release\net48\MEKOTEK.CAD.AddIn.dll")
)

$ErrorActionPreference = "Stop"

if (-not (Test-Path -LiteralPath $AddInPath)) {
    throw "Add-In DLL bulunamadı: $AddInPath"
}

$identity = [Security.Principal.WindowsIdentity]::GetCurrent()
$principal = New-Object Security.Principal.WindowsPrincipal($identity)
if (-not $principal.IsInRole([Security.Principal.WindowsBuiltInRole]::Administrator)) {
    throw "COM ve HKLM kaydı için bu betiği yönetici olarak çalıştırın."
}

$regAsm = Join-Path $env:WINDIR "Microsoft.NET\Framework64\v4.0.30319\regasm.exe"
if (-not (Test-Path -LiteralPath $regAsm)) {
    throw "64-bit RegAsm bulunamadı: $regAsm"
}

& $regAsm /codebase $AddInPath
if ($LASTEXITCODE -ne 0) {
    throw "RegAsm başarısız oldu. ExitCode=$LASTEXITCODE"
}

Write-Host "MEKOTEK CAD AUTOMATION Add-In kaydedildi."
Write-Host "SolidWorks 2025'i yeniden başlatın veya Araçlar > Eklentiler içinden etkinleştirin."
