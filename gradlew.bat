@echo off
set VERSION=8.9
set DIST=%USERPROFILE%\.gradle\wrapper\dists\gradle-%VERSION%-bin\local
set BIN=%DIST%\gradle-%VERSION%\bin\gradle.bat
if not exist "%BIN%" (
  mkdir "%DIST%" 2>nul
  echo Gradle %VERSION% is not cached. Downloading...
  powershell -NoProfile -ExecutionPolicy Bypass -Command "Invoke-WebRequest https://services.gradle.org/distributions/gradle-%VERSION%-bin.zip -OutFile '%DIST%\gradle.zip'; Expand-Archive -Force '%DIST%\gradle.zip' '%DIST%'"
  if errorlevel 1 exit /b 1
  del "%DIST%\gradle.zip"
)
call "%BIN%" -p "%~dp0" %*
