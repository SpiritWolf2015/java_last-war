@echo off
echo Starting Robot Client...
java -cp target/classes;target/dependency/* com.gzc.just.play.last.war.robot.client.RobotClientApplication %*
pause