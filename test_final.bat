@echo off
echo Starting Gate Server...
cd gate-server
start "Gate Server" cmd /c "mvn spring-boot:run > server.log 2>&1"

echo.
echo Waiting for server to start...
timeout /t 15

echo.
echo Starting Test Client...
cd ..\test
java simple_test_client

echo.
echo Server log:
type ..\gate-server\server.log

pause