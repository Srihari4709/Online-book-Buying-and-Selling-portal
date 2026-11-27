@echo off
setlocal
cd /d "%~dp0"
echo Starting ExamNest...
powershell.exe -NoProfile -ExecutionPolicy Bypass -File "%~dp0start.ps1"
if %ERRORLEVEL% NEQ 0 (
    pause
)
