[CmdletBinding()]
param(
    [string]$InstallDirectory = (Join-Path $env:LOCALAPPDATA "Programs\MEKOTEK\CAD Automation"),
    [string]$StartMenuDirectory = (Join-Path $env:APPDATA "Microsoft\Windows\Start Menu\Programs"),
    [switch]$Force
)

$ErrorActionPreference = "Stop"
Set-StrictMode -Version Latest

$InstallDirectory = [IO.Path]::GetFullPath($InstallDirectory)
$StartMenuDirectory = [IO.Path]::GetFullPath($StartMenuDirectory)
$installMarkerPath = Join-Path $InstallDirectory ".mekotek-install.json"
if (-not (Test-Path -LiteralPath $InstallDirectory -PathType Container)) {
    Write-Host "MEKOTEK CAD standalone uygulaması kurulu değil: $InstallDirectory"
    return
}
if (-not (Test-Path -LiteralPath $installMarkerPath -PathType Leaf)) {
    throw "Kurulum işareti bulunamadı. Güvenlik için bu klasör silinmedi: $InstallDirectory"
}

$install = Get-Content -LiteralPath $installMarkerPath -Raw | ConvertFrom-Json
$recordedInstallPath = [string]$install.InstallDirectory
$recordedPathMatches = $false
if (-not [string]::IsNullOrWhiteSpace($recordedInstallPath)) {
    $recordedPathMatches = [string]::Equals([IO.Path]::GetFullPath($recordedInstallPath), $InstallDirectory, [StringComparison]::OrdinalIgnoreCase)
}
if (($install.Product -ne "MEKOTEK CAD AUTOMATION") -or ($install.Component -ne "Standalone") -or (-not $recordedPathMatches)) {
    throw "Kurulum işareti hedefle eşleşmiyor. Güvenlik için dosyalar silinmedi: $InstallDirectory"
}

$runningApplication = Get-Process -Name "MEKOTEK.CAD.UI" -ErrorAction SilentlyContinue
if ($runningApplication) {
    throw "Kaldırmadan önce MEKOTEK CAD uygulamasını kapatın."
}

if (-not $Force) {
    $answer = Read-Host "MEKOTEK CAD uygulama dosyaları kaldırılsın mı? Kullanıcı günlükleri bu klasörün dışında korunur. (E/H)"
    if ($answer -notmatch "^(E|e|Y|y)$") {
        Write-Host "Kaldırma iptal edildi."
        return
    }
}

$shortcutPath = Join-Path $StartMenuDirectory "MEKOTEK CAD AUTOMATION.lnk"
if (Test-Path -LiteralPath $shortcutPath -PathType Leaf) {
    $shell = New-Object -ComObject WScript.Shell
    try {
        $shortcut = $shell.CreateShortcut($shortcutPath)
        try {
            $targetPath = [string]$shortcut.TargetPath
        }
        finally {
            [void][Runtime.InteropServices.Marshal]::FinalReleaseComObject($shortcut)
        }
    }
    finally {
        [void][Runtime.InteropServices.Marshal]::FinalReleaseComObject($shell)
    }

    $expectedExecutable = Join-Path $InstallDirectory "MEKOTEK.CAD.UI.exe"
    $shortcutTargetMatches = [string]::Equals([IO.Path]::GetFullPath($targetPath), [IO.Path]::GetFullPath($expectedExecutable), [StringComparison]::OrdinalIgnoreCase)
    if ($shortcutTargetMatches) {
        Remove-Item -LiteralPath $shortcutPath -Force
    }
    else {
        Write-Warning "Kısayol başka bir hedefe yöneldiği için korunuyor: $shortcutPath"
    }
}

$previousLocation = Get-Location
try {
    Set-Location -LiteralPath $env:TEMP
    Remove-Item -LiteralPath $InstallDirectory -Recurse -Force
}
finally {
    Set-Location -LiteralPath $previousLocation.Path
}

Write-Host "MEKOTEK CAD standalone uygulaması kaldırıldı."
Write-Host "%LOCALAPPDATA%\MEKOTEK altındaki kayıtlar ve kullanıcı dosyaları silinmedi."
