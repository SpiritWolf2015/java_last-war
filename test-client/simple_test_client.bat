@echo off
echo Starting simple test client using Maven...
cd test-client
mvn exec:java -Dexec.mainClass="com.gzc.just.play.last.war.test.client.ProtocolTestClient"
pause