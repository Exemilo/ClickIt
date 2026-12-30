@echo off
cd /d "%~dp0"
where py >nul 2>nul
if errorlevel 1 (
    python install.py
) else (
    py -3 install.py
)
if errorlevel 1 echo Installation stopped. Read the message above, then double-click to retry.
pause

