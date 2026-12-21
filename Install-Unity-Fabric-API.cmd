@echo off
setlocal DisableDelayedExpansion
pushd "%~dp0" || exit /b 1
python tools\unity.py fabric-api %*
set "UNITY_STATUS=%ERRORLEVEL%"
popd
exit /b %UNITY_STATUS%
