@echo off
title Minecraft server launcher
cd /d "%~dp0"
echo Keep this window open. To close everything safely, press Ctrl+C and wait for the world to save.
"%~dp0runtime\jdk\bin\java.exe" -Xmx128M --enable-native-access=ALL-UNNAMED "%~dp0launcher\Gatekeeper.java" "%~dp0gatekeeper.properties"
pause
