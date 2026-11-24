@echo off
echo Starting Gate Server...
cd gate-server
java -jar target\gate-server-1.0.0-exec.jar --mode=ALL_IN_ONE
cd ..