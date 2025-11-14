@echo off
echo Starting Gate Server in background...
cd gate-server
start "Gate Server" /min mvn spring-boot:run

echo Waiting for server to start...
timeout /t 20 /nobreak >nul

echo Starting Test Client...
cd ..\test-client
java -jar target/test-client-1.0.0.jar

pause