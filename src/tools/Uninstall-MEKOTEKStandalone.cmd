@echo off
setlocal
powershell.exe -NoLogo -NoProfile -ExecutionPolicy Bypass -File "%~dp0Uninstall-MEKOTEKStandalone.ps1"
set "RESULT=%ERRORLEVEL%"
if not "%RESULT%"=="0" echo Standalone kaldirma tamamlanamadi. Ekrandaki hata mesajini kontrol edin.
echo.
pause
exit /b %RESULT%
