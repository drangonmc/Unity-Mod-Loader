@echo off
setlocal DisableDelayedExpansion
set "UNITY_ARG_BASE=%CD%\."
if not defined UNITY_JVM_OPTS set "UNITY_JVM_OPTS=-Xms256m -Xmx2g"
pushd "%~dp0" || exit /b 1
if not exist "standalone-instance\" mkdir "standalone-instance" || exit /b 1
if not exist "plugins\" mkdir "plugins" || exit /b 1
set "UNITY_LOADER=%~dp0unity-loader-0.7.2-Beta.jar"
if not exist "%UNITY_LOADER%" set "UNITY_LOADER=%~dp0versions\0.7.2-Beta\unity-loader-0.7.2-Beta.jar"
pushd "standalone-instance" || exit /b 1
java "-Dmc.unity.argumentBase=%UNITY_ARG_BASE%" "-Dmc.unity.pluginsDir=%~dp0plugins" %UNITY_JVM_OPTS% -jar "%UNITY_LOADER%" --runtime-dir "%~dp0cache\0.7.2-Beta" nogui %*
set "UNITY_STATUS=%ERRORLEVEL%"
popd
popd
exit /b %UNITY_STATUS%
