@echo off
echo Starting Scene Server...
cd scene-server
java -jar target\scene-server-1.0.0-exec.jar --mode=ALL_IN_ONE
cd ..