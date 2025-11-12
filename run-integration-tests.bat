@echo off
echo 运行集成测试...
mvn test -pl integration-test -q
pause