@echo off
setlocal
set ROOT_DIR=%~dp0
set GRADLE_VERSION=8.13
if defined GRADLE_HOME if exist "%GRADLE_HOME%\bin\gradle.bat" (
  call "%GRADLE_HOME%\bin\gradle.bat" -p "%ROOT_DIR%" %*
  exit /b %ERRORLEVEL%
)
where gradle >nul 2>nul
if %ERRORLEVEL%==0 (
  gradle -p "%ROOT_DIR%" %*
  exit /b %ERRORLEVEL%
)
set CACHE_BASE=%USERPROFILE%\.gradle\axeron-bootstrap
set LOCAL_GRADLE=%CACHE_BASE%\gradle-%GRADLE_VERSION%
if not exist "%LOCAL_GRADLE%\bin\gradle.bat" (
  if not exist "%CACHE_BASE%" mkdir "%CACHE_BASE%"
  powershell -NoProfile -ExecutionPolicy Bypass -Command "$ProgressPreference='SilentlyContinue'; Invoke-WebRequest 'https://services.gradle.org/distributions/gradle-%GRADLE_VERSION%-bin.zip' -OutFile '%CACHE_BASE%\gradle.zip'; Expand-Archive -Force '%CACHE_BASE%\gradle.zip' '%CACHE_BASE%'"
  if errorlevel 1 exit /b 1
)
call "%LOCAL_GRADLE%\bin\gradle.bat" -p "%ROOT_DIR%" %*
exit /b %ERRORLEVEL%
