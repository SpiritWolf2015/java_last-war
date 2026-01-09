@echo off
cd /d %~dp0
mvn -pl scene-server -am clean compile -DskipTests -Dstyle.color=never > mvn_build_scene.log 2>&1
