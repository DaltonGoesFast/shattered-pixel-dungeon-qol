@echo off
setlocal EnableExtensions EnableDelayedExpansion

set "ROOT=%~dp0"
if "%ROOT:~-1%"=="\" set "ROOT=%ROOT:~0,-1%"

REM Resolve latest built desktop release JAR (build automatically if missing)
set "GAME_JAR="
for /f "delims=" %%F in ('dir /b /a-d /o-d "%ROOT%\desktop\build\libs\desktop-*.jar" 2^>nul') do (
    if not defined GAME_JAR set "GAME_JAR=%ROOT%\desktop\build\libs\%%F"
)

if not defined GAME_JAR (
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

if not defined GAME_JAR (
    echo [ERROR] Could not locate desktop\build\libs\desktop-*.jar.
    pause
    exit /b 1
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

if not defined JAVA_EXE (
    echo [ERROR] Neither javaw.exe nor java.exe was found on PATH or JAVA_HOME.
    pause
    exit /b 1
)

powershell.exe -NoProfile -Command "if (Get-CimInstance Win32_Process -Filter \"Name='javaw.exe' OR Name='java.exe'\" | Where-Object { $_.CommandLine -like '*desktop-*.jar*' }) { exit 0 } else { exit 1 }" >nul 2>&1
if errorlevel 1 (
    start "Shattered Pixel Dungeon" /D "%ROOT%" "!JAVA_EXE!" -jar "!GAME_JAR!"
)
exit /b 0
