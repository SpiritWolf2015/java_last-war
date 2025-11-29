@echo off
echo Starting All-in-One Server...
cd /d %~dp0
java -jar target\all-in-one-1.0.0.jar --spring.profiles.active=dev-all-in-one
pause
