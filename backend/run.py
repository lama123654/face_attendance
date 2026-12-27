# backend/run.py
# Starts the server. Press Ctrl+C to stop it.
#
# While developing, the server restarts itself whenever a code file is saved.
# start_server.bat turns that off (ATTENDANCE_RELOAD=0) for normal office use.

import os
from pathlib import Path

import uvicorn

BACKEND_FOLDER = Path(__file__).resolve().parent
RELOAD = os.getenv("ATTENDANCE_RELOAD", "1") == "1"

if __name__ == "__main__":
    uvicorn.run(
        "app.main:app",
        app_dir=str(BACKEND_FOLDER),
        host="0.0.0.0",     # accept connections from phones on the same Wi-Fi
        port=8000,
        reload=RELOAD,
        reload_dirs=[str(BACKEND_FOLDER / "app")] if RELOAD else None,
    )
