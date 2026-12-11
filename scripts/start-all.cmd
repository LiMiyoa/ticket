@echo off
cd /d "%~dp0.."
echo Starting campus ticket environment...
echo Keep this window minimized. Closing it may stop the services.
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0start-all.ps1" -ResetData
echo.
echo Environment is ready. This window can be minimized.
pause
