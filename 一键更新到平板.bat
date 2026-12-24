@echo off
setlocal
"%SystemRoot%\System32\WindowsPowerShell\v1.0\powershell.exe" -NoProfile -STA -ExecutionPolicy Bypass -File "%~dp0tools\tablet\Update-Tablet.ps1" -Install
set "result=%errorlevel%"
pause
exit /b %result%
