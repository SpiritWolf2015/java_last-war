@echo off
echo Starting Gate Server...
start "Gate Server" /min cmd /c "cd gate-server && mvn spring-boot:run"

echo.
echo Waiting for server to start...
timeout /t 10

echo.
echo Starting Test Client...
cd test-client
java -jar target/test-client-1.0.0.jar

pause