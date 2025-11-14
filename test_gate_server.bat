@echo off
echo Starting Gate Server in background...
start /B "" cmd /c "cd gate-server && mvn spring-boot:run"

echo.
echo Waiting for server to start...
ping 127.0.0.1 -n 15 > nul

echo.
echo Starting Test Client...
cd test
java simple_test_client

pause