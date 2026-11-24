@echo off
echo Starting LoginServer...
cd login-server
java -jar target\login-server-1.0.0-exec.jar --mode=ALL_IN_ONE
pause