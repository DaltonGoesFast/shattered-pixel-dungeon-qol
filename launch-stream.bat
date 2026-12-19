@echo off
setlocal EnableExtensions EnableDelayedExpansion

set "ROOT=%~dp0"
if "%ROOT:~-1%"=="\" set "ROOT=%ROOT:~0,-1%"

REM Detect -DryRun (case-insensitive) so dry runs never spawn the game
set "IS_DRYRUN=0"
for %%A in (%*) do (
    if /I "%%~A"=="-DryRun" set "IS_DRYRUN=1"
)

REM Resolve latest built desktop release JAR (build automatically if missing)
set "GAME_JAR="
for /f "delims=" %%F in ('dir /b /a-d /o-d "%ROOT%\desktop\build\libs\desktop-*.jar" 2^>nul') do (
    if not defined GAME_JAR set "GAME_JAR=%ROOT%\desktop\build\libs\%%F"
)

if not defined GAME_JAR (
    if "%IS_DRYRUN%"=="1" (
        echo [DryRun] Game JAR not found in desktop\build\libs\ ^(would run gradlew.bat :desktop:release^)
    ) else (
        echo [Game] Desktop release JAR not found. Building with gradlew.bat :desktop:release...
        pushd "%ROOT%"
        call "%ROOT%\gradlew.bat" :desktop:release
        if errorlevel 1 (
            popd
            echo [ERROR] Failed to build desktop release JAR.
            pause
            exit /b 1
        )
        popd
        for /f "delims=" %%F in ('dir /b /a-d /o-d "%ROOT%\desktop\build\libs\desktop-*.jar" 2^>nul') do (
            if not defined GAME_JAR set "GAME_JAR=%ROOT%\desktop\build\libs\%%F"
        )
    )
)

REM Resolve Java executable (prefer javaw.exe so no extra console window opens for the game)
set "JAVA_EXE="
if defined JAVA_HOME (
    if exist "%JAVA_HOME%\bin\javaw.exe" set "JAVA_EXE=%JAVA_HOME%\bin\javaw.exe"
)
if not defined JAVA_EXE (
    for /f "delims=" %%J in ('where javaw.exe 2^>nul') do (
        if not defined JAVA_EXE set "JAVA_EXE=%%J"
    )
)
if not defined JAVA_EXE (
    for /f "delims=" %%J in ('where java.exe 2^>nul') do (
        if not defined JAVA_EXE set "JAVA_EXE=%%J"
    )
)

if "%IS_DRYRUN%"=="1" (
    echo === Game Mod ^(DryRun^) ===
    if defined GAME_JAR (
        echo   [FOUND] JAR:  !GAME_JAR!
    ) else (
        echo   [MISSING] JAR: desktop\build\libs\desktop-*.jar
    )
    if defined JAVA_EXE (
        echo   [FOUND] Java: !JAVA_EXE!
    ) else (
        echo   [MISSING] Java: javaw.exe / java.exe not found on PATH or JAVA_HOME
    )
    echo.
) else (
    if not defined GAME_JAR (
        echo [ERROR] Could not locate desktop\build\libs\desktop-*.jar after build.
        pause
        exit /b 1
    )
    if not defined JAVA_EXE (
        echo [ERROR] Neither javaw.exe nor java.exe was found on PATH or JAVA_HOME.
        pause
        exit /b 1
    )
    echo [Game] Checking if Shattered Pixel Dungeon is already running...
    powershell.exe -NoProfile -Command "if (Get-CimInstance Win32_Process -Filter \"Name='javaw.exe' OR Name='java.exe'\" | Where-Object { $_.CommandLine -like '*desktop-*.jar*' }) { exit 0 } else { exit 1 }" >nul 2>&1
    if errorlevel 1 (
        echo [Game] Launching Shattered Pixel Dungeon ^(!GAME_JAR!^)...
        start "Shattered Pixel Dungeon" /D "%ROOT%" "!JAVA_EXE!" -jar "!GAME_JAR!"
    ) else (
        echo [Game] Shattered Pixel Dungeon is already running; skipping duplicate launch.
    )
)

REM Launch the 2.0 Stream Stack + Hub Watchdog in a visible console window
REM (Stream Deck runs .bat files hidden, so `start` guarantees a visible Hub window)
if "%IS_DRYRUN%"=="1" (
    powershell.exe -NoProfile -ExecutionPolicy Bypass -File "%ROOT%\scripts\launch-stream.ps1" %*
    exit /b %ERRORLEVEL%
)

start "SPD Stream Hub 2.0" /D "%ROOT%" powershell.exe -NoProfile -ExecutionPolicy Bypass -File "%ROOT%\scripts\launch-stream.ps1" %*
exit /b 0
