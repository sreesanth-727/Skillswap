@REM Maven Wrapper Windows script (only-script mode)
@echo off
setlocal EnableExtensions EnableDelayedExpansion

set "WRAPPER_DIR=%~dp0"
if "%WRAPPER_DIR:~-1%"=="\" set "WRAPPER_DIR=%WRAPPER_DIR:~0,-1%"

set "MAVEN_PROJECTBASEDIR=%MAVEN_BASEDIR%"
if "%MAVEN_PROJECTBASEDIR%"=="" set "MAVEN_PROJECTBASEDIR=%WRAPPER_DIR%"

set "PROPS_FILE=%WRAPPER_DIR%\.mvn\wrapper\maven-wrapper.properties"
if not exist "%PROPS_FILE%" (
    echo ERROR: Missing "%PROPS_FILE%" >&2
    exit /b 1
)

set "DIST_URL="
for /f "usebackq tokens=1,* delims==" %%A in ("%PROPS_FILE%") do (
    if /i "%%A"=="distributionUrl" set "DIST_URL=%%B"
)

if "%DIST_URL%"=="" (
    echo ERROR: distributionUrl not found in "%PROPS_FILE%" >&2
    exit /b 1
)

for %%F in ("%DIST_URL%") do set "DIST_ZIP=%%~nxF"
set "DIST_NAME=%DIST_ZIP:-bin.zip=%"
set "DIST_DIR=%USERPROFILE%\.m2\wrapper\dists\%DIST_NAME%"
set "MAVEN_HOME=%DIST_DIR%\%DIST_NAME%"

if not exist "%MAVEN_HOME%\bin\mvn.cmd" (
    echo Downloading Maven from %DIST_URL% ...
    if not exist "%DIST_DIR%" mkdir "%DIST_DIR%"
    set "TMP_ZIP=%TEMP%\mvnw-%RANDOM%-%DIST_ZIP%"
    powershell -NoProfile -ExecutionPolicy Bypass -Command ^
        "$ProgressPreference = 'SilentlyContinue'; [Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12; Invoke-WebRequest -Uri '%DIST_URL%' -OutFile '!TMP_ZIP!' -UseBasicParsing; Expand-Archive -Path '!TMP_ZIP!' -DestinationPath '%DIST_DIR%' -Force; Remove-Item -Path '!TMP_ZIP!' -Force"
    if errorlevel 1 (
        echo ERROR: Failed to download or extract Maven distribution. >&2
        exit /b 1
    )
)

call "%MAVEN_HOME%\bin\mvn.cmd" %*
exit /b %ERRORLEVEL%
