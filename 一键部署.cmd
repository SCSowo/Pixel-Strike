@echo off
pushd "%~dp0"
powershell.exe -NoProfile -ExecutionPolicy Bypass -File "%~dp0deploy.ps1" %*
set "result=%errorlevel%"
popd
if "%~1"=="" pause
exit /b %result%
