@echo off
rem Launch dev client B (username Dev2, game dir run-dev2) without Gradle.
rem Run it next to start-client-a.bat for dual-box testing.
rem Real work is in run-dev-client.ps1; keep this file ASCII-only and CRLF.
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0run-dev-client.ps1" -Run client2
