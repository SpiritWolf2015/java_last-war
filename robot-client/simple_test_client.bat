@echo off
echo Starting simple test client using Maven...
cd robot-client
mvn exec:java -Dexec.mainClass="com.gzc.just.play.last.war.robot.client.RobotProtocolClient"
pause