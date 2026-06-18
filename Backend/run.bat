@echo off
setlocal

:: ── Configure paths ────────────────────────────────────────────────────
set "JAVA_HOME=C:\Program Files\Java\jdk-21.0.10"
set "MVN=C:\Program Files\apache\apache-maven-3.9.9\apache-maven\src\bin\mvn.cmd"
set "PATH=%JAVA_HOME%\bin;%PATH%"

echo.
echo  AMS - Account Management System
echo  Java : %JAVA_HOME%
echo  Maven: %MVN%
echo.

:: ── Build ──────────────────────────────────────────────────────────────
echo [1/2] Building...
"%MVN%" package -DskipTests -q
if errorlevel 1 (
    echo BUILD FAILED. Check output above.
    pause
    exit /b 1
)

:: ── Run ───────────────────────────────────────────────────────────────
echo [2/2] Starting AMS on http://localhost:8080
echo       Open /install in your browser to set up the database.
echo.
"%JAVA_HOME%\bin\java.exe" -jar target\ams-2.5.0.jar

endlocal
