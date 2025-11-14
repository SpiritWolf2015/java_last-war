@echo off
echo Starting Gate Server...
cd gate-server
start "Gate Server" cmd /c "mvn spring-boot:run"

echo Waiting for server to start...
timeout /t 15 /nobreak >nul

echo Starting Test Client...
cd ..\test-client
start "Test Client" cmd /c "mvn exec:java -Dexec.mainClass=com.gzc.just.play.last.war.test.client.ProtocolTestClient"

pause