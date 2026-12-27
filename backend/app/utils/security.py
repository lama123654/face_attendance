# backend/app/utils/security.py
# Password checking, login tokens and Employee ID formatting.

from datetime import datetime, timedelta, timezone

import bcrypt
import jwt

from app import config

TOKEN_ALGORITHM = "HS256"

# Used when a username doesn't exist, so the reply takes the same time
# as a wrong password and doesn't reveal which usernames exist.
_DUMMY_HASH = bcrypt.hashpw(b"not-a-real-password", bcrypt.gensalt()).decode()


def hash_secret(plain_text):
    """Turn a password or PIN into a bcrypt hash for the database."""
    return bcrypt.hashpw(plain_text.encode("utf-8"), bcrypt.gensalt()).decode("utf-8")


def verify_secret(plain_text, saved_hash):
    """True if the typed password matches the saved hash."""
    try:
        return bcrypt.checkpw(plain_text.encode("utf-8"), saved_hash.encode("utf-8"))
    except ValueError:  # e.g. longer than bcrypt's 72-byte limit
        return False


def waste_same_time(plain_text):
    verify_secret(plain_text, _DUMMY_HASH)


def create_access_token(user_id, role, hours=None):
    """Make a signed token that says who logged in and as what."""
    now = datetime.now(timezone.utc)
    payload = {
        "sub": str(user_id),
        "role": role,  # "admin", "employee" or "kiosk"
        "iat": now,
        "exp": now + timedelta(hours=hours or config.TOKEN_EXPIRE_HOURS),
    }
    return jwt.encode(payload, config.SECRET_KEY, algorithm=TOKEN_ALGORITHM)


def decode_access_token(token):
    """Read a token. Raises jwt.PyJWTError if it is fake or expired."""
    return jwt.decode(token, config.SECRET_KEY, algorithms=[TOKEN_ALGORITHM],
                      options={"require": ["sub", "role", "exp"]})


def format_employee_code(employee_id):
    """1 -> EMP001"""
    return f"EMP{employee_id:03d}"


def parse_employee_code(text):
    """'EMP001', 'emp1' or '1' -> 1. Returns None if it isn't a valid ID."""
    cleaned = text.strip().upper()
    if cleaned.startswith("EMP"):
        cleaned = cleaned[3:]
    if not cleaned.isdigit() or len(cleaned) > 9:
        return None
    number = int(cleaned)
    return number if number > 0 else None
