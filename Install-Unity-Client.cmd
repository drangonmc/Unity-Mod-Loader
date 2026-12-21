@echo off
setlocal DisableDelayedExpansion
set "UNITY_LAUNCHER=%~1"
if not defined UNITY_LAUNCHER set "UNITY_LAUNCHER=%APPDATA%\.minecraft"
set "UNITY_LOADER=%~dp0unity-loader-1.0.0.jar"
if not exist "%UNITY_LOADER%" set "UNITY_LOADER=%~dp0versions\1.0.0\unity-loader-1.0.0.jar"
java %UNITY_JVM_OPTS% -jar "%UNITY_LOADER%" --install-client "%UNITY_LAUNCHER%\."
if errorlevel 1 exit /b 1
echo Create an installation for unity-standalone-1.0.0-26.2.
echo Game directory: "%~dp0standalone-client"
