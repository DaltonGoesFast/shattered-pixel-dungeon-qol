@echo off
setlocal EnableExtensions EnableDelayedExpansion

set "ROOT=%~dp0"
if "%ROOT:~-1%"=="\" set "ROOT=%ROOT:~0,-1%"
set "COMP_DIR=%ROOT%\companion"

REM Skip duplicate launch if Godot Companion is already running
powershell.exe -NoProfile -Command "if (Get-CimInstance Win32_Process | Where-Object { ($_.Name -like 'Godot*' -and $_.CommandLine -like '*companion*') -or $_.ExecutablePath -like '*\companion\build\*.exe' }) { exit 0 } else { exit 1 }" >nul 2>&1
if not errorlevel 1 (
    exit /b 0
)

REM Resolve Godot executable: GODOT_EXE -> companion\build\*.exe -> godot4/godot on PATH
set "COMP_EXE="
set "USE_PATH_ARG=0"

if defined GODOT_EXE (
    if exist "%GODOT_EXE%" (
        set "COMP_EXE=%GODOT_EXE%"
        set "USE_PATH_ARG=1"
    )
)

if not defined COMP_EXE (
    for /f "delims=" %%F in ('dir /b /a-d "%COMP_DIR%\build\*.exe" 2^>nul') do (
        if not defined COMP_EXE (
            set "COMP_EXE=%COMP_DIR%\build\%%F"
            set "USE_PATH_ARG=0"
        )
    )
)

if not defined COMP_EXE (
    for %%C in (godot4.exe godot.exe godot-4.exe) do (
        if not defined COMP_EXE (
            for /f "delims=" %%P in ('where %%C 2^>nul') do (
                if not defined COMP_EXE (
                    set "COMP_EXE=%%P"
                    set "USE_PATH_ARG=1"
                )
            )
        )
    )
)

if not defined COMP_EXE (
    echo [ERROR] Godot 4 executable not found. Set GODOT_EXE or export to companion\build\.
    pause
    exit /b 1
)

if "%USE_PATH_ARG%"=="1" (
    start "" /D "%COMP_DIR%" "!COMP_EXE!" --path "%COMP_DIR%"
) else (
    start "" /D "%COMP_DIR%\build" "!COMP_EXE!"
)
exit /b 0
