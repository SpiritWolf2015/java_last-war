@echo off
echo 启动简化版LoginServer...
cd e:/learn/projects/cpp/lastWar/Server_2015021/java_last-war/login-server
mvn spring-boot:run -Dspring-boot.run.mainClass=com.lastwar.loginserver.SimpleLoginServerApplication -Dspring-boot.run.arguments="--server.port=8080"
pause