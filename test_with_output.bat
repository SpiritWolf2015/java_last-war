@echo off
echo Starting Gate Server...
start "Gate Server" cmd /k "cd gate-server && mvn spring-boot:run"

echo.
echo Waiting for server to start...
timeout /t 10

echo.
echo Starting Test Client in a separate window...
start "Test Client" cmd /k "cd test-client && java -jar target/test-client-1.0.0.jar"

echo.
echo Both servers are running in separate windows.
echo You can check their output in those windows.
pause