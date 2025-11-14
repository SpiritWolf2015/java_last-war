@echo off
echo Running a simple test to check message ID encoding...

echo Creating test message...
cd test-client
java -cp "target/classes;../common/target/classes" -Djava.ext.dirs="%USERPROFILE%\.m2\repository" SimpleMessageTest

pause