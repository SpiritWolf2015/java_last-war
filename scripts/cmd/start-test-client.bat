@echo off
echo Starting Robot Client...
cd robot-client
java -jar target\robot-client-1.0.0-exec.jar --mode=ALL_IN_ONE
cd ..