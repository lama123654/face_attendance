# backend/app/main.py
# The starting point of the API.

import logging

from fastapi import Depends, FastAPI, HTTPException
from sqlalchemy import text
from sqlalchemy.exc import SQLAlchemyError
from sqlalchemy.orm import Session

from app import config
from app.database import get_db
from app.routes import admins, attendance, auth, dashboard, employees, face, kiosk, me, reports, settings

logger = logging.getLogger("uvicorn.error")

# With SHOW_API_DOCS=0 in .env, /docs, /redoc and /openapi.json are switched off.
# The app does not use them, so it works the same either way.
app = FastAPI(
    title="Office Attendance API",
    version="1.0.0",
    docs_url="/docs" if config.SHOW_API_DOCS else None,
    redoc_url="/redoc" if config.SHOW_API_DOCS else None,
    openapi_url="/openapi.json" if config.SHOW_API_DOCS else None,
)

app.include_router(auth.router)
app.include_router(employees.router)
app.include_router(face.router)
app.include_router(kiosk.router)
app.include_router(attendance.router)
app.include_router(dashboard.router)
app.include_router(settings.router)
app.include_router(admins.router)
app.include_router(reports.router)
app.include_router(me.router)


@app.get("/", tags=["System"])
def home():
    """Shows that the server is running."""
    return {"message": "Office Attendance API is running"}


@app.get("/health", tags=["System"])
def health(db: Session = Depends(get_db)):
    """Shows that the server can read from MySQL."""
    try:
        admins = db.execute(text("SELECT COUNT(*) FROM admins")).scalar_one()
        settings = db.execute(text("SELECT COUNT(*) FROM office_settings")).scalar_one()
    except SQLAlchemyError as error:
        # Details go to the terminal only, not to the person calling the API
        logger.error("Database check failed: %s", error)
        raise HTTPException(status_code=503, detail="Database is not available")

    return {
        "database": "connected",
        "admin_account_exists": admins > 0,
        "office_settings_exist": settings > 0,
    }
