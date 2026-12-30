@echo off
cd /d "%~dp0"
where py >nul 2>nul
if errorlevel 1 (
    python lan_receiver.py
) else (
    py -3 lan_receiver.py
)
pause
