# backend/app/utils/dependencies.py
# Protects APIs: get_current_admin and get_current_employee check the token
# sent by the app and load the logged-in account.

import jwt
from fastapi import Depends, HTTPException, status
from fastapi.security import HTTPAuthorizationCredentials, HTTPBearer
from sqlalchemy.orm import Session

from app.database import get_db
from app.models import Admin, Employee
from app.utils.security import decode_access_token

bearer_scheme = HTTPBearer(auto_error=False)


def _not_logged_in(message="Please log in again"):
    return HTTPException(
        status_code=status.HTTP_401_UNAUTHORIZED,
        detail=message,
        headers={"WWW-Authenticate": "Bearer"},
    )


def _user_id_from_token(credentials, required_role):
    if credentials is None:
        raise _not_logged_in("Login required")
    try:
        payload = decode_access_token(credentials.credentials)
        user_id = int(payload["sub"])
    except (jwt.PyJWTError, ValueError):
        raise _not_logged_in("Invalid or expired login. Please log in again")

    if payload["role"] != required_role:
        raise HTTPException(status_code=status.HTTP_403_FORBIDDEN,
                            detail="You are not allowed to use this feature")
    if user_id < 1 and required_role != "kiosk":
        raise _not_logged_in()
    return user_id


def get_current_admin(
    credentials: HTTPAuthorizationCredentials = Depends(bearer_scheme),
    db: Session = Depends(get_db),
) -> Admin:
    admin_id = _user_id_from_token(credentials, "admin")
    admin = db.get(Admin, admin_id)
    # Checked on every request, so a deactivated admin is locked out at once
    if admin is None or admin.account_status != "ACTIVE":
        raise _not_logged_in()
    return admin


def get_current_employee(
    credentials: HTTPAuthorizationCredentials = Depends(bearer_scheme),
    db: Session = Depends(get_db),
) -> Employee:
    employee_id = _user_id_from_token(credentials, "employee")
    employee = db.get(Employee, employee_id)
    if employee is None or employee.employment_status != "ACTIVE":
        raise _not_logged_in()
    return employee


def get_current_kiosk(
    credentials: HTTPAuthorizationCredentials = Depends(bearer_scheme),
) -> int:
    """Only an office tablet activated by an admin passes this check."""
    return _user_id_from_token(credentials, "kiosk")
