@echo off
cd /d %~dp0
mvn clean install -DskipTests -Dstyle.color=never > mvn_build_all_install.log 2>&1
