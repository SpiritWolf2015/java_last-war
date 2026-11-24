@echo off
echo 启动简化版LoginServer...
cd login-server
java -jar target\login-server-1.0.0-exec.jar --mode=ALL_IN_ONE
pause