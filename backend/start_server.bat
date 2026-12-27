@echo off
REM start_server.bat - double-click to start the Office Attendance server.
REM Keep this window open while the app is in use. Close it to stop the server.

title Office Attendance Server
cd /d "%~dp0"

if not exist "venv\Scripts\python.exe" (
    echo The Python environment was not found in %~dp0venv
    echo Run the setup steps first.
    pause
    exit /b 1
)

echo ================================================
echo   Office Attendance Server
echo ================================================
echo.
echo Phones on the same Wi-Fi should use one of these addresses
echo in the app (Server settings), followed by :8000
ipconfig | findstr /c:"IPv4"
echo.
echo Starting... keep this window open.
echo.

set ATTENDANCE_RELOAD=0
"venv\Scripts\python.exe" run.py

echo.
echo The server has stopped.
pause
