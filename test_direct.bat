@echo off
echo Starting Gate Server...
cd gate-server
start "Gate Server" cmd /c "mvn spring-boot:run > server.log 2>&1"

echo.
echo Waiting for server to start...
timeout /t 10

echo.
echo Starting Simple Test Client...
cd ..\test
java simple_test_client > client.log 2>&1

echo.
echo Client output:
type client.log

echo.
echo Server log:
type ..\gate-server\server.log

pause