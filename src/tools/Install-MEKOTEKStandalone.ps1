[CmdletBinding()]
param(
    [string]$SourceDirectory = (Join-Path $PSScriptRoot "..\Standalone"),
    [string]$InstallDirectory = (Join-Path $env:LOCALAPPDATA "Programs\MEKOTEK\CAD Automation"),
    [string]$StartMenuDirectory = (Join-Path $env:APPDATA "Microsoft\Windows\Start Menu\Programs"),
    [switch]$ReplaceExisting
)

$ErrorActionPreference = "Stop"
Set-StrictMode -Version Latest

function Assert-OfflinePrerequisites {
    if (-not [Environment]::Is64BitOperatingSystem -or [Environment]::OSVersion.Version.Major -lt 10) {
        throw "MEKOTEK CAD Phase 1 yalnızca Windows 10/11 x64 üzerinde desteklenir."
    }

    $architecture = $env:PROCESSOR_ARCHITECTURE
    if ($env:PROCESSOR_ARCHITEW6432) {
        $architecture = $env:PROCESSOR_ARCHITEW6432
    }
    if ($architecture -ne "AMD64") {
        throw "Desteklenen işlemci mimarisi AMD64/x64'tür. Bulunan: $architecture"
    }

    $registry = [Microsoft.Win32.RegistryKey]::OpenBaseKey(
        [Microsoft.Win32.RegistryHive]::LocalMachine,
        [Microsoft.Win32.RegistryView]::Registry64)
    try {
        $frameworkKey = $registry.OpenSubKey("SOFTWARE\Microsoft\NET Framework Setup\NDP\v4\Full")
        if ($null -eq $frameworkKey) {
            throw ".NET Framework 4.8 bulunamadı. Çevrimdışı kurulum paketi runtime indirmez."
        }
        try {
            $release = $frameworkKey.GetValue("Release", 0)
        }
        finally {
            $frameworkKey.Dispose()
        }
    }
    finally {
        $registry.Dispose()
    }

    if ([int]$release -lt 528040) {
        throw ".NET Framework 4.8 veya daha yenisi gerekiyor. Kurulum çevrimiçi indirme yapmaz."
    }
}

function Get-ShortcutTarget {
    param(
        [Parameter(Mandatory = $true)][object]$Shell,
        [Parameter(Mandatory = $true)][string]$ShortcutPath
    )

    $shortcut = $Shell.CreateShortcut($ShortcutPath)
    try {
        return [string]$shortcut.TargetPath
    }
    finally {
        [void][Runtime.InteropServices.Marshal]::FinalReleaseComObject($shortcut)
    }
}

function New-ApplicationShortcut {
    param(
        [Parameter(Mandatory = $true)][object]$Shell,
        [Parameter(Mandatory = $true)][string]$ShortcutPath,
        [Parameter(Mandatory = $true)][string]$ExecutablePath,
        [Parameter(Mandatory = $true)][string]$WorkingDirectory
    )

    $shortcut = $Shell.CreateShortcut($ShortcutPath)
    try {
        $shortcut.TargetPath = $ExecutablePath
        $shortcut.WorkingDirectory = $WorkingDirectory
        $shortcut.Description = "MEKOTEK CAD AUTOMATION - SolidWorks 2025 Phase 1"
        $shortcut.IconLocation = "$ExecutablePath,0"
        $shortcut.Save()
    }
    finally {
        [void][Runtime.InteropServices.Marshal]::FinalReleaseComObject($shortcut)
    }
}

Assert-OfflinePrerequisites

if ([string]::IsNullOrWhiteSpace($env:LOCALAPPDATA) -or [string]::IsNullOrWhiteSpace($env:APPDATA)) {
    throw "Windows kullanıcı profili yolları bulunamadı."
}

$SourceDirectory = [IO.Path]::GetFullPath($SourceDirectory)
$InstallDirectory = [IO.Path]::GetFullPath($InstallDirectory)
$StartMenuDirectory = [IO.Path]::GetFullPath($StartMenuDirectory)
$executableSource = Join-Path $SourceDirectory "MEKOTEK.CAD.UI.exe"
if (-not (Test-Path -LiteralPath $SourceDirectory -PathType Container)) {
    throw "Standalone yayın klasörü bulunamadı: $SourceDirectory"
}
if (-not (Test-Path -LiteralPath $executableSource -PathType Leaf)) {
    throw "MEKOTEK.CAD.UI.exe bulunamadı. Zip paketinin tamamını çıkarıp tekrar deneyin."
}
$sameSourceAndInstall = [string]::Equals($SourceDirectory, $InstallDirectory, [StringComparison]::OrdinalIgnoreCase)
$installInsideSource = $InstallDirectory.StartsWith($SourceDirectory.TrimEnd('\') + '\', [StringComparison]::OrdinalIgnoreCase)
$sourceInsideInstall = $SourceDirectory.StartsWith($InstallDirectory.TrimEnd('\') + '\', [StringComparison]::OrdinalIgnoreCase)
if ($sameSourceAndInstall -or $installInsideSource -or $sourceInsideInstall) {
    throw "Kurulum hedefi kaynak paket klasörünün içine yerleştirilemez."
}

$shortcutPath = Join-Path $StartMenuDirectory "MEKOTEK CAD AUTOMATION.lnk"
$installMarkerPath = Join-Path $InstallDirectory ".mekotek-install.json"
$wasInstalled = Test-Path -LiteralPath $InstallDirectory -PathType Container

if ($wasInstalled) {
    if (-not (Test-Path -LiteralPath $installMarkerPath -PathType Leaf)) {
        throw "Hedef klasör zaten var ve MEKOTEK kurulum işareti içermiyor. Hiçbir dosyanın üzerine yazılmadı: $InstallDirectory"
    }

    $previousInstall = Get-Content -LiteralPath $installMarkerPath -Raw | ConvertFrom-Json
    $previousInstallPath = [string]$previousInstall.InstallDirectory
    $previousInstallPathMatches = $false
    if (-not [string]::IsNullOrWhiteSpace($previousInstallPath)) {
        $previousInstallPathMatches = [string]::Equals([IO.Path]::GetFullPath($previousInstallPath), $InstallDirectory, [StringComparison]::OrdinalIgnoreCase)
    }
    if (($previousInstall.Product -ne "MEKOTEK CAD AUTOMATION") -or ($previousInstall.Component -ne "Standalone") -or (-not $previousInstallPathMatches)) {
        throw "Hedef klasör başka bir uygulamaya ait görünüyor. Hiçbir dosyanın üzerine yazılmadı: $InstallDirectory"
    }

    if (-not $ReplaceExisting) {
        $answer = Read-Host "MEKOTEK CAD zaten kurulu. Aynı adlı uygulama dosyaları güncellensin mi? (E/H)"
        if ($answer -notmatch "^(E|e|Y|y)$") {
            Write-Host "Güncelleme iptal edildi; mevcut dosyalar değiştirilmedi."
            return
        }
    }
}

if (Test-Path -LiteralPath $shortcutPath -PathType Leaf) {
    $shellForCheck = New-Object -ComObject WScript.Shell
    try {
        $existingTarget = Get-ShortcutTarget -Shell $shellForCheck -ShortcutPath $shortcutPath
    }
    finally {
        [void][Runtime.InteropServices.Marshal]::FinalReleaseComObject($shellForCheck)
    }
    $expectedShortcutTarget = [IO.Path]::GetFullPath((Join-Path $InstallDirectory "MEKOTEK.CAD.UI.exe"))
    $shortcutTargetMatches = [string]::Equals([IO.Path]::GetFullPath($existingTarget), $expectedShortcutTarget, [StringComparison]::OrdinalIgnoreCase)
    if (-not $shortcutTargetMatches) {
        throw "Başlat menüsündeki aynı adlı kısayol başka bir hedefe gidiyor. Kısayol değiştirilmedi: $shortcutPath"
    }
}

$runningApplication = Get-Process -Name "MEKOTEK.CAD.UI" -ErrorAction SilentlyContinue
if ($runningApplication) {
    throw "Güncellemeden önce MEKOTEK CAD uygulamasını kapatın."
}

New-Item -ItemType Directory -Path $InstallDirectory -Force | Out-Null
New-Item -ItemType Directory -Path $StartMenuDirectory -Force | Out-Null
Get-ChildItem -LiteralPath $SourceDirectory -Force | ForEach-Object {
    if ($_.Name -ne ".mekotek-install.json") {
        Copy-Item -LiteralPath $_.FullName -Destination (Join-Path $InstallDirectory $_.Name) -Recurse -Force
    }
}

$installedExecutable = Join-Path $InstallDirectory "MEKOTEK.CAD.UI.exe"
if (-not (Test-Path -LiteralPath $installedExecutable -PathType Leaf)) {
    throw "Uygulama dosyaları hedef klasöre kopyalanamadı."
}

$version = [Diagnostics.FileVersionInfo]::GetVersionInfo($installedExecutable).FileVersion
$marker = [ordered]@{
    Product = "MEKOTEK CAD AUTOMATION"
    Component = "Standalone"
    InstallDirectory = $InstallDirectory
    Version = $version
    InstalledAtUtc = [DateTime]::UtcNow.ToString("o")
}
$marker | ConvertTo-Json | Set-Content -LiteralPath $installMarkerPath -Encoding UTF8

$shell = New-Object -ComObject WScript.Shell
try {
    New-ApplicationShortcut -Shell $shell -ShortcutPath $shortcutPath `
        -ExecutablePath $installedExecutable -WorkingDirectory $InstallDirectory
}
finally {
    [void][Runtime.InteropServices.Marshal]::FinalReleaseComObject($shell)
}

Write-Host "MEKOTEK CAD AUTOMATION kuruldu: $InstallDirectory"
Write-Host "Başlat menüsünde 'MEKOTEK CAD AUTOMATION' kısayolu oluşturuldu."
Write-Host "Kurulum sırasında hiçbir çevrimiçi hizmet kullanılmadı. SolidWorks işlevleri için yerel SolidWorks 2025 gerekir."
