# backend/app/config.py
# Reads the private settings from backend/.env

import os
from pathlib import Path

from dotenv import load_dotenv

ENV_FILE = Path(__file__).resolve().parent.parent / ".env"
load_dotenv(ENV_FILE)


def required(name):
    """Return a setting, or stop with a clear message if it is missing."""
    value = os.getenv(name)
    if not value:
        raise RuntimeError(f"{name} is missing. Check the file {ENV_FILE}")
    return value


# Database
DB_HOST = required("DB_HOST")
DB_PORT = int(required("DB_PORT"))
DB_NAME = required("DB_NAME")
DB_USER = required("DB_USER")
DB_PASSWORD = required("DB_PASSWORD")

# Login tokens
SECRET_KEY = required("SECRET_KEY")
if len(SECRET_KEY) < 32:
    raise RuntimeError("SECRET_KEY is too short. Generate one as shown in the guide.")
TOKEN_EXPIRE_HOURS = int(os.getenv("TOKEN_EXPIRE_HOURS", "8"))
KIOSK_TOKEN_EXPIRE_DAYS = int(os.getenv("KIOSK_TOKEN_EXPIRE_DAYS", "365"))

# Office time zone: attendance times always come from the server clock in this zone
OFFICE_TIMEZONE = os.getenv("OFFICE_TIMEZONE", "Asia/Kathmandu")

# PIN backup: after this many wrong PINs, the PIN is locked for some minutes
PIN_MAX_ATTEMPTS = int(os.getenv("PIN_MAX_ATTEMPTS", "5"))
PIN_LOCK_MINUTES = int(os.getenv("PIN_LOCK_MINUTES", "15"))

# Admin login: after this many wrong passwords, the account is locked for some minutes
ADMIN_MAX_LOGIN_ATTEMPTS = int(os.getenv("ADMIN_MAX_LOGIN_ATTEMPTS", "5"))
ADMIN_LOCK_MINUTES = int(os.getenv("ADMIN_LOCK_MINUTES", "15"))

# API documentation pages (/docs, /redoc): 1 while developing, 0 for the demo / real use
SHOW_API_DOCS = os.getenv("SHOW_API_DOCS", "1") == "1"
