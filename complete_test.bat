@echo off
echo Starting Gate Server...
cd gate-server
start "Gate Server" /min cmd /c "mvn spring-boot:run"

echo Waiting for server to start...
timeout /t 20 /nobreak >nul

echo Starting Test Client...
cd ..\test-client
call simple_test_client.bat

pause