@echo off
setlocal enabledelayedexpansion
pushd "%~dp0" || exit /b 1

echo === Building Quoridor portable Windows executable ===

where jpackage >nul 2>nul
if errorlevel 1 (
    echo ERROR: jpackage was not found on PATH. Ensure JDK 23 is installed and on PATH.
    popd
    exit /b 1
)

call "%~dp0mvnw.cmd" clean package -DskipTests
if errorlevel 1 (
    echo ERROR: Maven package failed.
    popd
    exit /b 1
)

if exist "%~dp0target\modules" rmdir /s /q "%~dp0target\modules"
if exist "%~dp0target\modules" (
    echo ERROR: Could not clear target\modules. Close any program using it and try again.
    popd
    exit /b 1
)
mkdir "%~dp0target\modules"

call "%~dp0mvnw.cmd" dependency:copy-dependencies -DincludeScope=runtime -DoutputDirectory="%~dp0target\modules"
if errorlevel 1 (
    echo ERROR: Failed to copy runtime dependencies.
    popd
    exit /b 1
)

copy /y "%~dp0target\Quoridor-1.0-SNAPSHOT.jar" "%~dp0target\modules\" >nul
if errorlevel 1 (
    echo ERROR: Failed to copy application JAR into target\modules.
    popd
    exit /b 1
)

rem Remove empty classifier-less JavaFX stub jars so jpackage does not see duplicate modules
for %%F in ("%~dp0target\modules\javafx-*.jar") do (
    echo %%~nF | findstr /i /c:"-win" >nul
    if errorlevel 1 del /q "%%F"
)

if exist "%~dp0dist\Quoridor" rmdir /s /q "%~dp0dist\Quoridor"
if exist "%~dp0dist\Quoridor" (
    echo ERROR: Could not remove existing dist\Quoridor. Close Quoridor.exe or any open folder inside dist and retry.
    popd
    exit /b 1
)
if not exist "%~dp0dist" mkdir "%~dp0dist"
if exist "%~dp0dist\Quoridor-win-x64.zip" del /q "%~dp0dist\Quoridor-win-x64.zip"

jpackage ^
    --type app-image ^
    --name Quoridor ^
    --app-version 1.0.0 ^
    --dest "%~dp0dist" ^
    --module-path "%~dp0target\modules" ^
    --module org.project.quoridor/org.project.quoridor.Main ^
    --jlink-options "--strip-debug --no-man-pages --no-header-files"
if errorlevel 1 (
    echo ERROR: jpackage failed.
    popd
    exit /b 1
)

if not exist "%~dp0dist\Quoridor\Quoridor.exe" (
    echo ERROR: jpackage exited cleanly, but dist\Quoridor\Quoridor.exe was not created.
    popd
    exit /b 1
)

powershell -NoProfile -Command "Compress-Archive -Path '%~dp0dist\Quoridor' -DestinationPath '%~dp0dist\Quoridor-win-x64.zip' -Force"
if errorlevel 1 (
    echo ERROR: Failed to create release zip archive.
    popd
    exit /b 1
)

if not exist "%~dp0dist\Quoridor-win-x64.zip" (
    echo ERROR: Release zip archive was not created.
    popd
    exit /b 1
)

echo.
echo Build succeeded.
echo Executable: "%~dp0dist\Quoridor\Quoridor.exe"
echo Release zip: "%~dp0dist\Quoridor-win-x64.zip"
popd
exit /b 0
