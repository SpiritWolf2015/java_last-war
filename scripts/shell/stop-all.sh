#!/bin/bash
# Stop all server services
echo "Stopping all server services..."

# Find and kill Java processes
pkill -f "gate-server-1.0.0.jar"
pkill -f "scene-server-1.0.0.jar"
pkill -f "login-server-1.0.0.jar"
pkill -f "central-server-1.0.0.jar"
pkill -f "balance-server-1.0.0.jar"

echo "All servers have been stopped"