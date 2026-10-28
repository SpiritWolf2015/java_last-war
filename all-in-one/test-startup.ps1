# Test All-in-One server startup
$jarPath = "c:\lastWar\Server_2015021\java_last-war\all-in-one\target\all-in-one-1.0.0.jar"
$logFile = "c:\lastWar\Server_2015021\java_last-war\all-in-one\startup.log"

# Start the Java process and redirect its output to the log file
Write-Host "Starting All-in-One Server, logging to $logFile"
Start-Process -FilePath "java" -ArgumentList "-jar `"$jarPath`"" -RedirectStandardOutput $logFile -RedirectStandardError $logFile -PassThru

# Wait 5 seconds for the application to start
Start-Sleep -Seconds 5

# Read the log file to check the startup status
Write-Host "=== Startup Log ===" 
Get-Content $logFile | Select-String "SceneServer|BalanceServer|started successfully|Ready|error|Error" | Select-Object -Last 30

Write-Host "=== Full Log (Last 50 lines) ===" 
Get-Content $logFile | Select-Object -Last 50
