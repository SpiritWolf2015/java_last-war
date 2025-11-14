@echo off
echo Starting Gate Server...
start /B "" cmd /c "cd gate-server && mvn spring-boot:run > server.log 2>&1"

echo.
echo Waiting for server to start...
ping 127.0.0.1 -n 10 > nul

echo.
echo Starting Test Client...
cd test
java simple_test_client

echo.
echo Server log:
type ..\gate-server\server.log

pause