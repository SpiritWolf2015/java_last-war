@echo off
echo Starting Gate Server...
cd gate-server
start "Gate Server" /min cmd /c "mvn spring-boot:run"

echo.
echo Please wait for the Gate Server to start completely.
echo When you see "Gate Server started successfully on port: 40001", press any key to continue...
pause

echo.
echo Starting Test Client...
cd ..\test-client
mvn exec:java -Dexec.mainClass="com.gzc.just.play.last.war.test.client.ProtocolTestClient"

pause