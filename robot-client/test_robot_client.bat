@echo off
echo Starting Robot Client with test profile...
java -cp target/classes;target/dependency/* com.gzc.just.play.last.war.robotclient.RobotClientApplication --spring.profiles.active=test-robot %*
pause