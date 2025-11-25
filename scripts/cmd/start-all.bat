@echo off
echo Starting all servers...

start "Login Server" start-login-server.bat
timeout /t 3 > nul
start "Central Server" start-central-server.bat
timeout /t 3 > nul
start "Balance Server" start-balance-server.bat
timeout /t 3 > nul
start "Scene Server" start-scene-server.bat
timeout /t 3 > nul
start "Gate Server" start-gate-server.bat
timeout /t 3 > nul
start "Robot Client" start-test-client.bat

echo All servers started.
echo Use 'run-integration-tests.bat' to run integration tests.