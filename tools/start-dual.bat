@echo off
rem Open both dev clients in separate windows (dual-box helper).
rem Client A: Dev / run-dev. Client B: Dev2 / run-dev2.
rem Run `gradlew.bat build` first so build/classes holds the current code.
setlocal
cd /d "%~dp0.."
echo Starting client A (Dev) ...
start "Superbia dev A (Dev)" cmd /c powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0run-dev-client.ps1" -Run client
echo Waiting 20 seconds ...
timeout /t 20 /nobreak >nul
echo Starting client B (Dev2) ...
start "Superbia dev B (Dev2)" cmd /c powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0run-dev-client.ps1" -Run client2
endlocal
exit /b 0
