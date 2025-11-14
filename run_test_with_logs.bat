@echo off
echo Starting Gate Server...
start "Gate Server" /min cmd /c "cd gate-server && mvn spring-boot:run > server.log 2>&1"

echo.
echo Waiting for server to start...
timeout /t 5

echo.
echo Starting Test Client...
cd test-client
java -jar target/test-client-1.0.0.jar > client.log 2>&1

echo.
echo Client output:
type client.log

echo.
echo Server log:
type ../gate-server/server.log

pause