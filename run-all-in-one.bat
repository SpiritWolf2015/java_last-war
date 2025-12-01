@echo off
echo Starting Last War All-in-One Server...
echo.
cd /d "%~dp0"
java -jar "all-in-one/target/all-in-one-1.0.0.jar" --spring.profiles.active=dev-all-in-one --spring.main.allow-bean-definition-overriding=false
pause