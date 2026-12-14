@echo off
setlocal EnableExtensions

set "ROOT=%~dp0"
if "%ROOT:~-1%"=="\" set "ROOT=%ROOT:~0,-1%"

set "IS_DRYRUN=0"
for %%A in (%*) do (
    if /I "%%~A"=="-DryRun" set "IS_DRYRUN=1"
)

if "%IS_DRYRUN%"=="1" (
    powershell.exe -NoProfile -ExecutionPolicy Bypass -File "%ROOT%\scripts\restart-hub.ps1" %*
    exit /b %ERRORLEVEL%
)

start "SPD Stream Hub 2.0" /D "%ROOT%" powershell.exe -NoProfile -ExecutionPolicy Bypass -File "%ROOT%\scripts\restart-hub.ps1" %*
exit /b 0
