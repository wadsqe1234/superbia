@echo off
rem Launch dev client A (username Dev, game dir run-dev) without Gradle.
rem Bypasses the DSH run panel single-instance rule and Gradle build lock.
rem Real work is in run-dev-client.ps1; keep this file ASCII-only and CRLF.
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0run-dev-client.ps1" -Run client
