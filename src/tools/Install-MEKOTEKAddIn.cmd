@echo off
setlocal
powershell -NoProfile -ExecutionPolicy Bypass -Command "$p = Start-Process powershell.exe -ArgumentList '-NoProfile -ExecutionPolicy Bypass -File \"%~dp0Register-MEKOTEKAddIn.ps1\"' -Verb RunAs -Wait -PassThru; exit $p.ExitCode"
if errorlevel 1 (
  echo Add-In kaydi basarisiz oldu.
) else (
  echo Add-In kaydi tamamlandi. SolidWorks 2025'i yeniden baslatin.
)
pause
