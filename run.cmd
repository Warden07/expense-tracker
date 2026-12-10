@echo off
setlocal
cd /d "%~dp0"
if not exist "build\install\expense-tracker\bin\expense-tracker.bat" (
    echo Build the application first: gradle installDist
    pause
    exit /b 1
)
call "build\install\expense-tracker\bin\expense-tracker.bat"
if errorlevel 1 pause
