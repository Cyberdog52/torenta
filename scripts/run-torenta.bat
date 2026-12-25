@echo off
setlocal

set "SCRIPT_DIR=%~dp0"
set "APP_DIR=%SCRIPT_DIR%app"

if not exist "%APP_DIR%" (
  echo Portable layout not found. Expected app\ next to this script.
  exit /b 1
)

set "APP_JAR=%APP_DIR%\torenta.jar"

if not exist "%APP_JAR%" (
  echo Backend jar not found at %APP_JAR%.
  exit /b 1
)
"%SCRIPT_DIR%runtime\bin\java.exe" -jar "%APP_JAR%"
