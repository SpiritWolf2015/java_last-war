@echo off
echo Starting all servers...

start "Scene Server" /D start-scene-server.bat
timeout /t 3 > nul
start "Gate Server" /D start-gate-server.bat
timeout /t 3 > nul
start "Test Client" /D start-test-client.bat

echo All servers started.