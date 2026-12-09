@echo off
setlocal
powershell -NoProfile -ExecutionPolicy Bypass -Command "$p = Start-Process powershell.exe -ArgumentList '-NoProfile -ExecutionPolicy Bypass -File \"%~dp0Unregister-MEKOTEKAddIn.ps1\"' -Verb RunAs -Wait -PassThru; exit $p.ExitCode"
if errorlevel 1 (
  echo Add-In kaydi kaldirilamadi.
) else (
  echo Add-In kaydi kaldirildi.
)
pause
