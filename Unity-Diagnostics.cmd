@echo off
setlocal
set "UNITY_LOADER=%~dp0unity-loader-0.5.3-Beta.2.jar"
if not exist "%UNITY_LOADER%" set "UNITY_LOADER=%~dp0versions\0.5.3-Beta.2\unity-loader-0.5.3-Beta.2.jar"
if not exist "%~dp0standalone-instance\" mkdir "%~dp0standalone-instance" || exit /b 1
pushd "%~dp0standalone-instance" || exit /b 1
java "-Dmc.unity.pluginsDir=%~dp0plugins" -jar "%UNITY_LOADER%" --diagnose
set "UNITY_STATUS=%ERRORLEVEL%"
popd
exit /b %UNITY_STATUS%
