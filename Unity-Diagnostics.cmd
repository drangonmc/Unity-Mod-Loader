@echo off
setlocal DisableDelayedExpansion
set "UNITY_LOADER=%~dp0unity-loader-0.7.2-Beta.jar"
if not exist "%UNITY_LOADER%" set "UNITY_LOADER=%~dp0versions\0.7.2-Beta\unity-loader-0.7.2-Beta.jar"
if not exist "%~dp0standalone-instance\" mkdir "%~dp0standalone-instance" || exit /b 1
pushd "%~dp0standalone-instance" || exit /b 1
java %UNITY_JVM_OPTS% "-Dmc.unity.pluginsDir=%~dp0plugins" -jar "%UNITY_LOADER%" --diagnose
set "UNITY_STATUS=%ERRORLEVEL%"
popd
exit /b %UNITY_STATUS%
