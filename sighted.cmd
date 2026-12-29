@echo off
setlocal
cd /d "%~dp0"
if not defined JAVA_HOME if exist ".gradle\java-home.txt" set /p JAVA_HOME=<".gradle\java-home.txt"
if defined JAVA_HOME if not exist "%JAVA_HOME%\bin\java.exe" set "JAVA_HOME="
if /i "%~1"=="server" goto server
if /i "%~1"=="client" goto client
if /i "%~1"=="verify" goto verify
call gradlew.bat preview
exit /b %errorlevel%
:server
node server\feed.mjs
exit /b %errorlevel%
:client
call gradlew.bat run
exit /b %errorlevel%
:verify
node --test server\feed.test.mjs server\board.test.mjs
if errorlevel 1 exit /b 1
node server\verify.mjs
exit /b %errorlevel%
